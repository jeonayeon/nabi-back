
package com.nabi.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.leveltest.LevelTestHomeResponseDto;
import com.nabi.dto.leveltest.LevelTestHomeResponseDto.InProgressTest;
import com.nabi.dto.leveltest.LevelTestHomeResponseDto.RecentResult;
import com.nabi.dto.leveltest.LevelTestHomeResponseDto.PendingAnalysis;

import com.nabi.dto.leveltest.LevelTestSubmitResponseDto.ScoreSummary;
import com.nabi.dto.leveltest.LevelTestAnalysisResponseDto.AnalysisResult;

import com.nabi.entity.LevelTestSession;
import com.nabi.entity.LevelTestAnswer;

import com.nabi.repository.LevelTestSessionRepository;
import com.nabi.repository.LevelTestSessionQuestionRepository;
import com.nabi.repository.LevelTestAnswerRepository;
import com.nabi.repository.SubjectRepository;
import com.nabi.util.LevelTestSubjectCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LevelTestHomeServiceImpl
        implements LevelTestHomeService {

    private final LevelTestSessionRepository sessionRepository;

    private final LevelTestSessionQuestionRepository
            sessionQuestionRepository;

    private final LevelTestAnswerRepository answerRepository;

    private final SubjectRepository subjectRepository;

    private final ObjectMapper objectMapper;


    // ========================================
    // 학년 및 학습 목표
    // ========================================

    private static final Map<Integer, String> GRADE_NAMES =
            Map.of(
                    7, "중1",
                    8, "중2",
                    9, "중3",
                    10, "고1",
                    11, "고2",
                    12, "고3"
            );

    private static final Map<String, String> GOAL_NAMES =
            Map.of(
                    "NAESIN", "내신",
                    "JEONGSI", "수능",
                    "UNDECIDED", "미정"
            );

    private static final int TIME_LIMIT_PER_SUBJECT = 30;


    // ========================================
    // 1. 레벨테스트 홈 화면 조회
    // ========================================

    @Override
    public LevelTestHomeResponseDto getHome(Long memberId) {

        // 1-1. 회원 검증
        if (memberId == null || memberId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 인증이 필요합니다."
            );
        }


        // 1-2. 회원의 전체 응시 세션 조회
        List<LevelTestSession> sessions =
                sessionRepository
                        .findByMember_MemberIdOrderByStartedAtDescSessionIdDesc(
                                memberId
                        );


        // 1-3. 전체 생성 세션 수
        long totalSessionCount = sessions.size();


        // 1-4. 제출 완료 세션 수
        long submittedCount = sessions.stream()

                .filter(session ->
                        isSubmittedStatus(session.getStatus())
                )

                .count();


        // 1-5. AI 분석 완료 세션 수
        long completedCount = sessions.stream()

                .filter(session ->
                        "COMPLETED".equals(session.getStatus())
                        && session.getCompletedAt() != null
                )

                .count();


        // 1-6. 진행 중인 최근 응시 세션 조회
        LevelTestSession activeSession = sessions.stream()

                .filter(session ->
                        "IN_PROGRESS".equals(session.getStatus())
                )

                .findFirst()

                .orElse(null);


        // 1-7. 진행 중인 시험 데이터 구성
        InProgressTest inProgressTest =
                activeSession == null

                ? null

                : buildInProgressTest(activeSession);


        // 1-8. 최근 분석 완료 세션 조회
        LevelTestSession recentSession = sessions.stream()

                .filter(session ->
                        "COMPLETED".equals(session.getStatus())
                        && session.getCompletedAt() != null
                )

                .max(
                        Comparator.comparing(
                                LevelTestSession::getStartedAt
                        ).thenComparing(
                                LevelTestSession::getSessionId
                        )
                )

                .orElse(null);


        // 1-9. 최근 분석 완료 결과 구성
        RecentResult recentResult =
                recentSession == null

                ? null

                : buildRecentResult(recentSession);


        // 1-10. AI 분석 미완료 세션 조회
        List<PendingAnalysis> pendingAnalyses =
                new ArrayList<>();

        for (LevelTestSession session : sessions) {

            if ("SUBMITTED".equals(session.getStatus())
                    || "ANALYZING".equals(session.getStatus())) {

                pendingAnalyses.add(
                        buildPendingAnalysis(session)
                );
            }
        }


        // 1-11. 최종 응답 반환
        return LevelTestHomeResponseDto.builder()

                .success(true)

                .isTestCompleted(completedCount > 0)

                .totalSessionCount(totalSessionCount)

                .submittedCount(submittedCount)

                .completedCount(completedCount)

                .hasInProgressTest(
                        inProgressTest != null
                )

                .hasPendingAnalysis(
                        !pendingAnalyses.isEmpty()
                )

                .inProgressTest(inProgressTest)

                .recentResult(recentResult)

                .pendingAnalyses(pendingAnalyses)

                .message(
                        "레벨테스트 홈 정보를 조회했습니다."
                )

                .build();
    }


    // ========================================
    // 2. 진행 중인 테스트 데이터 구성
    // ========================================

    private InProgressTest buildInProgressTest(
            LevelTestSession session
    ) {

        Long sessionId = session.getSessionId();


        // 2-1. 응시 과목 조회
        List<String> subjects = readSubjects(session);

        List<String> subjectNames =
                resolveSubjectNames(subjects);


        // 2-2. 학습 목표 조회
        String goal = readGoal(session);


        // 2-3. 전체 출제 문항 수 조회
        int totalQuestionCount = Math.toIntExact(
                sessionQuestionRepository
                        .countBySession_SessionId(sessionId)
        );


        // 2-4. 학생 저장 답안 조회
        List<LevelTestAnswer> answers =
                answerRepository
                        .findBySessionQuestion_Session_SessionId(
                                sessionId
                        );


        // 2-5. 응답 상태별 문항 수 집계
        int answeredCount = 0;

        int unknownCount = 0;

        for (LevelTestAnswer answer : answers) {

            String studentAnswer =
                    answer.getStudentAnswer();

            if ("UNKNOWN".equals(studentAnswer)) {

                unknownCount++;

            } else if (studentAnswer != null
                    && studentAnswer.matches("[1-5]")) {

                answeredCount++;
            }
        }


        // 2-6. 미응답 문항 수
        int unansweredCount = Math.max(
                0,
                totalQuestionCount
                        - answeredCount
                        - unknownCount
        );


        // 2-7. 진행률 계산
        int progressRate = totalQuestionCount == 0

                ? 0

                : Math.min(
                        100,
                        (int) Math.round(
                                (answeredCount + unknownCount)
                                * 100.0
                                / totalQuestionCount
                        )
                );


        // 2-8. 제한 시간 확인
        int timeLimitMinutes =
                session.getTimeLimitMinutes() == null

                ? subjects.size() * TIME_LIMIT_PER_SUBJECT

                : session.getTimeLimitMinutes();


        // 2-9. 실제 남은 시험 시간 계산
        LocalDateTime now = LocalDateTime.now();

        int remainingSeconds =
                calculateRemainingSeconds(
                        session,
                        timeLimitMinutes,
                        now
                );

        boolean expired = remainingSeconds <= 0;

        boolean timerRunning =
                session.getTimerStartedAt() != null
                && !expired;


        // 2-10. 진행 중인 테스트 반환
        return InProgressTest.builder()

                .sessionId(sessionId)

                .gradeLevel(session.getGradeLevel())

                .gradeName(
                        resolveGradeName(
                                session.getGradeLevel()
                        )
                )

                .goal(goal)

                .goalName(
                        GOAL_NAMES.getOrDefault(
                                goal,
                                "미정"
                        )
                )

                .subjects(subjects)

                .subjectNames(subjectNames)

                .status(session.getStatus())

                .timeLimitMinutes(timeLimitMinutes)

                .remainingSeconds(remainingSeconds)

                .timerRunning(timerRunning)

                .expired(expired)

                .totalQuestionCount(totalQuestionCount)

                .answeredCount(answeredCount)

                .unknownCount(unknownCount)

                .unansweredCount(unansweredCount)

                .progressRate(progressRate)

                .startedAt(session.getStartedAt())

                .build();
    }


    // ========================================
    // 3. 최근 분석 완료 결과 구성
    // ========================================

    private RecentResult buildRecentResult(
            LevelTestSession session
    ) {

        List<String> subjects = readSubjects(session);


        // 기존 Java 채점 결과
        ScoreSummary score = readJson(
                session.getScore(),
                new TypeReference<ScoreSummary>() {}
        );


        // 기존 AI 종합 분석 결과
        AnalysisResult analysis = readJson(
                session.getAnalysis(),
                new TypeReference<AnalysisResult>() {}
        );


        return RecentResult.builder()

                .sessionId(session.getSessionId())

                .gradeLevel(session.getGradeLevel())

                .gradeName(
                        resolveGradeName(
                                session.getGradeLevel()
                        )
                )

                .subjects(subjects)

                .subjectNames(
                        resolveSubjectNames(subjects)
                )

                .totalQuestionCount(
                        score.getTotalQuestionCount()
                )

                .correctCount(
                        score.getCorrectCount()
                )

                .scoreRate(score.getScoreRate())

                .overallLevel(
                        analysis.getOverallLevel()
                )

                .startedAt(session.getStartedAt())

                .completedAt(session.getCompletedAt())

                .build();
    }


    // ========================================
    // 4. AI 분석 미완료 데이터 구성
    // ========================================

    private PendingAnalysis buildPendingAnalysis(
            LevelTestSession session
    ) {

        List<String> subjects = readSubjects(session);

        ScoreSummary score = readJson(
                session.getScore(),
                new TypeReference<ScoreSummary>() {}
        );


        return PendingAnalysis.builder()

                .sessionId(session.getSessionId())

                .gradeName(
                        resolveGradeName(
                                session.getGradeLevel()
                        )
                )

                .subjects(subjects)

                .subjectNames(
                        resolveSubjectNames(subjects)
                )

                .status(session.getStatus())

                .scoreRate(score.getScoreRate())

                .submittedAt(session.getSubmittedAt())

                .build();
    }


    // ========================================
    // 5. 실제 남은 시험 시간 계산
    // ========================================

    private int calculateRemainingSeconds(
            LevelTestSession session,
            int timeLimitMinutes,
            LocalDateTime now
    ) {

        int totalSeconds = timeLimitMinutes * 60;

        int remainingSeconds =
                session.getRemainingSeconds() == null

                ? totalSeconds

                : session.getRemainingSeconds();


        // 최초 시작 전 또는 중간 저장 상태
        if (session.getTimerStartedAt() == null) {

            return Math.max(
                    0,
                    Math.min(
                            totalSeconds,
                            remainingSeconds
                    )
            );
        }


        // 타이머 시작 이후 경과 시간 계산
        Duration elapsed = Duration.between(
                session.getTimerStartedAt(),
                now
        );

        long elapsedSeconds = elapsed.isNegative()

                ? 0

                : elapsed.getSeconds()
                    + (elapsed.getNano() > 0 ? 1 : 0);


        return (int) Math.max(
                0,
                Math.min(
                        totalSeconds,
                        remainingSeconds - elapsedSeconds
                )
        );
    }


    // ========================================
    // 6. 제출 완료 상태 확인
    // ========================================

    private boolean isSubmittedStatus(String status) {

        return "SUBMITTED".equals(status)
                || "ANALYZING".equals(status)
                || "COMPLETED".equals(status);
    }


    // ========================================
    // 7. 학년명 반환
    // ========================================

    private String resolveGradeName(Integer gradeLevel) {

        if (gradeLevel == null) {

            return "학년 미분류";
        }

        return GRADE_NAMES.getOrDefault(
                gradeLevel,
                "학년 미분류"
        );
    }


    // ========================================
    // 8. 응시 과목 JSON 조회
    // ========================================

    private List<String> readSubjects(
            LevelTestSession session
    ) {

        return readJson(
                session.getSubjectsJson(),
                new TypeReference<List<String>>() {}
        );
    }


    // ========================================
    // 9. 과목명 변환
    // ========================================

    private List<String> resolveSubjectNames(
            List<String> subjects
    ) {

        return subjects.stream()

                .map(code ->
                        subjectRepository.findById(
                                LevelTestSubjectCode.toDb(code)
                        )

                                .map(subject ->
                                        subject.getName()
                                )

                                .orElse(code)
                )

                .collect(Collectors.toList());
    }


    // ========================================
    // 10. 학습 목표 조회
    // ========================================

    private String readGoal(LevelTestSession session) {

        String scopeJson = session.getScopeJson();

        if (scopeJson == null || scopeJson.isBlank()) {

            return "UNDECIDED";
        }

        Map<String, Object> scopeData = readJson(
                scopeJson,
                new TypeReference<Map<String, Object>>() {}
        );

        Object goal = scopeData.get("goal");

        return goal == null

                ? "UNDECIDED"

                : goal.toString();
    }


    // ========================================
    // 11. JSON 데이터 변환
    // ========================================

    private <T> T readJson(
            String json,
            TypeReference<T> type
    ) {

        if (json == null || json.isBlank()) {

            throw new IllegalStateException(
                    "레벨테스트 JSON 데이터가 존재하지 않습니다."
            );
        }

        try {

            T result = objectMapper.readValue(json, type);

            if (result == null) {

                throw new IllegalStateException(
                        "레벨테스트 JSON 데이터가 비어 있습니다."
                );
            }

            return result;

        } catch (JsonProcessingException e) {

            throw new IllegalStateException(
                    "레벨테스트 JSON 변환에 실패했습니다.",
                    e
            );
        }
    }

    // 응시 메인에서는 전체 이력과 미분석 세션 목록을 읽지 않는다.
    @Override
    public LevelTestHomeResponseDto getActiveHome(Long memberId) {
        InProgressTest active = sessionRepository
                .findFirstByMember_MemberIdAndStatusOrderByStartedAtDescSessionIdDesc(
                        memberId, "IN_PROGRESS")
                .map(this::buildInProgressTest)
                .orElse(null);

        return LevelTestHomeResponseDto.builder()
                .success(true)
                .hasInProgressTest(active != null)
                .inProgressTest(active)
                .submittedCount(sessionRepository.countByMember_MemberIdAndStatusIn(
                        memberId, List.of("SUBMITTED", "ANALYZING", "COMPLETED")))
                .hasPendingAnalysis(sessionRepository.existsByMember_MemberIdAndStatus(
                        memberId, "ANALYZING"))
                .completedCount(sessionRepository.countByMember_MemberIdAndStatusAndCompletedAtIsNotNull(
                        memberId, "COMPLETED"))
                .build();
    }
}
