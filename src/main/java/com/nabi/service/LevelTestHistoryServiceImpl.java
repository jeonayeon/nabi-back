
package com.nabi.service;

import com.nabi.dto.leveltest.LevelTestSubjectHistoryDto;
import com.nabi.dto.leveltest.LevelTestSubjectHistoryDto.Entry;
import com.nabi.util.LevelTestSubjectCode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.leveltest.LevelTestHistoryResponseDto;
import com.nabi.dto.leveltest.LevelTestHistoryResponseDto.HistoryItem;
import com.nabi.dto.leveltest.LevelTestHistoryResponseDto.SubjectResult;

import com.nabi.dto.leveltest.LevelTestSubmitResponseDto.ScoreSummary;
import com.nabi.dto.leveltest.LevelTestSubmitResponseDto.SubjectScore;
import com.nabi.dto.leveltest.LevelTestAnalysisResponseDto.AnalysisResult;

import com.nabi.entity.LevelTestSession;

import com.nabi.repository.LevelTestSessionRepository;
import com.nabi.repository.SubjectRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LevelTestHistoryServiceImpl
        implements LevelTestHistoryService {

    private final LevelTestSessionRepository sessionRepository;

    private final SubjectRepository subjectRepository;

    private final ObjectMapper objectMapper;


    // ========================================
    // 공통 설정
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
    // 1. 레벨테스트 응시 기록 조회
    // ========================================

    @Override
    public LevelTestHistoryResponseDto getHistory(
            Long memberId
    ) {

        // 1-1. 회원 인증 검증
        if (memberId == null || memberId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 인증이 필요합니다."
            );
        }


        // 1-2. 회원별 전체 세션 최신순 조회
        List<LevelTestSession> sessions =
                sessionRepository
                        .findByMember_MemberIdOrderByStartedAtDescSessionIdDesc(
                                memberId
                        );


        // 1-3. 진행 중인 시험 확인
        LevelTestSession activeSession = sessions.stream()

                .filter(session ->
                        "IN_PROGRESS".equals(
                                session.getStatus()
                        )
                )

                .findFirst()

                .orElse(null);


        // 1-4. 제출 완료된 응시 기록만 추출
        List<LevelTestSession> submittedSessions =
                sessions.stream()

                        .filter(session ->
                                isSubmittedStatus(
                                        session.getStatus()
                                )
                        )

                        .collect(Collectors.toList());


        // 1-5. 개별 응시 기록 구성
        List<HistoryItem> histories =
                new ArrayList<>();

        for (int i = 0; i < submittedSessions.size(); i++) {

            LevelTestSession session =
                    submittedSessions.get(i);

            HistoryItem item =
                    buildHistoryItem(
                            session,
                            i == 0
                    );

            histories.add(item);
        }


        // 1-6. 비교 가능한 이전 시험 존재 여부 설정
        for (int i = 0; i < histories.size(); i++) {

            HistoryItem current = histories.get(i);

            boolean canCompare = false;

            if ("COMPLETED".equals(current.getStatus())) {

                for (int j = i + 1; j < histories.size(); j++) {

                    HistoryItem previous = histories.get(j);

                    if (isComparable(current, previous)) {

                        canCompare = true;

                        break;
                    }
                }
            }

            current.setCanCompare(canCompare);
        }


        // 1-7. 전체 응시 기록 수
        long totalCount = histories.size();


        // 1-8. AI 분석 완료 횟수
        long completedCount = submittedSessions.stream()

                .filter(session ->
                        "COMPLETED".equals(session.getStatus())
                        && session.getCompletedAt() != null
                )

                .count();


        // 1-9. AI 분석 미완료 횟수
        long pendingAnalysisCount = submittedSessions.stream()

                .filter(session ->
                        "SUBMITTED".equals(session.getStatus())
                        || "ANALYZING".equals(session.getStatus())
                )

                .count();


        // 1-10. 최근 응시 정답률
        BigDecimal latestScoreRate =
                histories.isEmpty()

                ? null

                : histories.get(0).getScoreRate();


        // 1-11. 최고 정답률
        BigDecimal highestScoreRate = histories.stream()

                .map(HistoryItem::getScoreRate)

                .filter(Objects::nonNull)

                .max(BigDecimal::compareTo)

                .orElse(null);


        // 1-12. 최종 결과 반환
        return LevelTestHistoryResponseDto.builder()

                .success(true)

                .totalCount(totalCount)

                .completedCount(completedCount)

                .pendingAnalysisCount(pendingAnalysisCount)

                .hasInProgressTest(activeSession != null)

                .inProgressSessionId(
                        activeSession == null
                        ? null
                        : activeSession.getSessionId()
                )

                .latestScoreRate(latestScoreRate)

                .highestScoreRate(highestScoreRate)

                .histories(histories)

                .message(
                        "레벨테스트 응시 기록을 조회했습니다."
                )

                .build();
    }


    // ========================================
    // 2. 개별 응시 기록 구성
    // ========================================

    private HistoryItem buildHistoryItem(
            LevelTestSession session,
            boolean latest
    ) {

        // 2-1. 응시 과목 조회
        List<String> subjects = readJson(
                session.getSubjectsJson(),
                new TypeReference<List<String>>() {}
        );

        List<String> subjectNames =
                resolveSubjectNames(subjects);


        // 2-2. 응시 목표 및 범위 조회
        JsonNode scopeData = readScopeData(session);

        String goal = scopeData.path("goal")
                .asText("UNDECIDED");

        Map<String, String> scopes =
                readScopes(scopeData);


        // 2-3. 기존 Java 채점 결과 조회
        ScoreSummary score = readJson(
                session.getScore(),
                new TypeReference<ScoreSummary>() {}
        );


        // 2-4. AI 학습 수준 조회
        String overallLevel = null;

        if ("COMPLETED".equals(session.getStatus())
                && session.getAnalysis() != null
                && !session.getAnalysis().isBlank()) {

            AnalysisResult analysis = readJson(
                    session.getAnalysis(),
                    new TypeReference<AnalysisResult>() {}
            );

            overallLevel = analysis.getOverallLevel();
        }


        // 2-5. 과목별 채점 결과 구성
        List<SubjectResult> subjectResults =
                buildSubjectResults(score);


        // 2-6. 제한 시간 조회
        int timeLimitMinutes =
                session.getTimeLimitMinutes() == null

                ? subjects.size() * TIME_LIMIT_PER_SUBJECT

                : session.getTimeLimitMinutes();


        // 2-7. 실제 시험 소요 시간 계산
        Integer elapsedSeconds =
                calculateElapsedSeconds(
                        session,
                        timeLimitMinutes
                );


        // 2-8. 개별 응시 기록 반환
        return HistoryItem.builder()

                .sessionId(session.getSessionId())

                .status(session.getStatus())

                .latest(latest)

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

                .scopes(scopes)

                .subjects(subjects)

                .subjectNames(subjectNames)

                .startedAt(session.getStartedAt())

                .submittedAt(session.getSubmittedAt())

                .completedAt(session.getCompletedAt())

                .timeLimitMinutes(timeLimitMinutes)

                .elapsedSeconds(elapsedSeconds)

                .totalQuestionCount(
                        score.getTotalQuestionCount()
                )

                .correctCount(score.getCorrectCount())

                .wrongCount(score.getWrongCount())

                .answeredCount(score.getAnsweredCount())

                .unknownCount(score.getUnknownCount())

                .unansweredCount(
                        score.getUnansweredCount()
                )

                .scoreRate(score.getScoreRate())

                .overallLevel(overallLevel)

                .subjectResults(subjectResults)

                .canViewResult(true)

                // 이후 비교 대상 검사에서 설정
                .canCompare(false)

                .canAnalyze(
                        "SUBMITTED".equals(
                                session.getStatus()
                        )
                )

                .build();
    }


    // ========================================
    // 3. 과목별 채점 결과 구성
    // ========================================

    private List<SubjectResult> buildSubjectResults(
            ScoreSummary score
    ) {

        List<SubjectResult> results =
                new ArrayList<>();

        if (score.getSubjectScores() == null) {

            return results;
        }

        for (SubjectScore subject :
                score.getSubjectScores()) {

            SubjectResult result =
                    SubjectResult.builder()

                            .subjectCode(
                                    subject.getSubjectCode()
                            )

                            .subjectName(
                                    subject.getSubjectName()
                            )

                            .totalQuestionCount(
                                    subject.getTotalQuestionCount()
                            )

                            .correctCount(
                                    subject.getCorrectCount()
                            )

                            .wrongCount(
                                    subject.getWrongCount()
                            )

                            .unknownCount(
                                    subject.getUnknownCount()
                            )

                            .unansweredCount(
                                    subject.getUnansweredCount()
                            )

                            .scoreRate(
                                    subject.getScoreRate()
                            )

                            .build();

            results.add(result);
        }

        return results;
    }


    // ========================================
    // 4. 이전 응시 결과 비교 가능 여부
    // ========================================

    private boolean isComparable(
            HistoryItem current,
            HistoryItem previous
    ) {

        // AI 분석 완료된 시험만 비교
        if (!"COMPLETED".equals(current.getStatus())
                || !"COMPLETED".equals(previous.getStatus())
                || current.getCompletedAt() == null
                || previous.getCompletedAt() == null) {

            return false;
        }


        // 동일 세션 비교 차단
        if (Objects.equals(
                current.getSessionId(),
                previous.getSessionId()
        )) {

            return false;
        }


        // 동일 학년 확인
        if (!Objects.equals(
                current.getGradeLevel(),
                previous.getGradeLevel()
        )) {

            return false;
        }


        // 동일 학습 목표 확인
        if (!Objects.equals(
                current.getGoal(),
                previous.getGoal()
        )) {

            return false;
        }


        // 동일 응시 과목 구성 확인
        // 과목의 순서는 비교 조건에서 제외
        if (!new HashSet<>(current.getSubjects())
                .equals(
                        new HashSet<>(
                                previous.getSubjects()
                        )
                )) {

            return false;
        }


        // 동일 응시 범위 확인
        if (!Objects.equals(
                current.getScopes(),
                previous.getScopes()
        )) {

            return false;
        }


        // 전체 출제 문항 수 일치 확인
        if (!Objects.equals(
                current.getTotalQuestionCount(),
                previous.getTotalQuestionCount()
        )) {

            return false;
        }

        return current.getScoreRate() != null
                && previous.getScoreRate() != null;
    }


    // ========================================
    // 5. 제출 완료 상태 확인
    // ========================================

    private boolean isSubmittedStatus(String status) {

        return "SUBMITTED".equals(status)

                || "ANALYZING".equals(status)

                || "COMPLETED".equals(status);
    }


    // ========================================
    // 6. 시험 소요 시간 계산
    // ========================================

    private Integer calculateElapsedSeconds(
            LevelTestSession session,
            int timeLimitMinutes
    ) {

        if (session.getRemainingSeconds() == null) {

            return null;
        }

        int totalSeconds =
                timeLimitMinutes * 60;

        int remainingSeconds =
                Math.max(
                        0,
                        Math.min(
                                totalSeconds,
                                session.getRemainingSeconds()
                        )
                );

        return totalSeconds - remainingSeconds;
    }


    // ========================================
    // 7. 학년명 변환
    // ========================================

    private String resolveGradeName(
            Integer gradeLevel
    ) {

        if (gradeLevel == null) {

            return "학년 미분류";
        }

        return GRADE_NAMES.getOrDefault(
                gradeLevel,
                "학년 미분류"
        );
    }


    // ========================================
    // 8. 과목명 변환
    // ========================================

    private List<String> resolveSubjectNames(
            List<String> subjects
    ) {

        return subjects.stream()

                .map(code ->
                        subjectRepository.findById(code)

                                .map(subject ->
                                        subject.getName()
                                )

                                .orElse(code)
                )

                .collect(Collectors.toList());
    }


    // ========================================
    // 9. 응시 범위 JSON 조회
    // ========================================

    private JsonNode readScopeData(
            LevelTestSession session
    ) {

        String scopeJson = session.getScopeJson();

        if (scopeJson == null || scopeJson.isBlank()) {

            return objectMapper.createObjectNode();
        }

        try {

            JsonNode node =
                    objectMapper.readTree(scopeJson);

            if (node == null || !node.isObject()) {

                throw new IllegalStateException(
                        "레벨테스트 범위 정보가 올바르지 않습니다."
                );
            }

            return node;

        } catch (JsonProcessingException e) {

            throw new IllegalStateException(
                    "레벨테스트 범위 정보 변환에 실패했습니다.",
                    e
            );
        }
    }


    // ========================================
    // 10. 과목별 응시 범위 조회
    // ========================================

    private Map<String, String> readScopes(
            JsonNode scopeData
    ) {

        JsonNode scopesNode =
                scopeData.path("scopes");

        if (scopesNode.isMissingNode()
                || scopesNode.isNull()) {

            return Collections.emptyMap();
        }

        if (!scopesNode.isObject()) {

            throw new IllegalStateException(
                    "과목별 응시 범위 형식이 올바르지 않습니다."
            );
        }

        return objectMapper.convertValue(
                scopesNode,
                new TypeReference<Map<String, String>>() {}
        );
    }


    // ========================================
    // 11. 공통 JSON 데이터 변환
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

            T result = objectMapper.readValue(
                    json,
                    type
            );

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

    @Override
    public LevelTestSubjectHistoryDto getSubjectHistory(Long memberId, String subject, int page) {
        if (memberId == null || memberId <= 0) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        if (!List.of("KOR", "ENG", "MATH").contains(subject) || page < 0 || page > Integer.MAX_VALUE / 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "과목 또는 페이지가 올바르지 않습니다.");
        }

        Page<LevelTestSession> sessions = sessionRepository.findSubjectHistory(
                memberId, subject, PageRequest.of(page, 6));
        List<Entry> entries = sessions.stream()
                .map(session -> subjectEntry(session, subject))
                .collect(Collectors.toList());

        LevelTestSubjectHistoryDto.LevelTestSubjectHistoryDtoBuilder result =
                LevelTestSubjectHistoryDto.builder()
                        .subjectCode(subject)
                        .totalCount(sessions.getTotalElements())
                        .hasMore(sessions.hasNext())
                        .entries(entries);

        if (page == 0 && entries.size() > 0 && entries.get(0).getScoreRate() != null) {
            LevelTestSession latest = sessions.getContent().get(0);
            String goal = entries.get(0).getGoal();
            String scope = entries.get(0).getScope();
            if (goal != null && scope != null) {
                sessionRepository.findPreviousSubjectTest(memberId, subject,
                        latest.getSessionId(), latest.getGradeLevel(), goal, scope)
                        .ifPresent(previous -> result
                                .previousRate(subjectRate(previous, subject))
                                .previousStartedAt(previous.getStartedAt()));
            }
        }
        return result.build();
    }

    // 과목 점수가 누락된 경우 종합 정답률로 대체하지 않는다.
    private BigDecimal subjectRate(LevelTestSession session, String subject) {
        ScoreSummary score = readJson(session.getScore(), new TypeReference<ScoreSummary>() {});
        if (score == null || score.getSubjectScores() == null) return null;
        for (SubjectScore item : score.getSubjectScores()) {
            if (subject.equals(LevelTestSubjectCode.toApi(item.getSubjectCode()))) {
                return item.getScoreRate();
            }
        }
        return null;
    }

    private Entry subjectEntry(LevelTestSession session, String subject) {
        String level = null;
        if ("COMPLETED".equals(session.getStatus()) && session.getAnalysis() != null
                && !session.getAnalysis().isBlank()) {
            AnalysisResult analysis = readJson(session.getAnalysis(), new TypeReference<AnalysisResult>() {});
            if (analysis != null && analysis.getSubjectAnalyses() != null) {
                level = analysis.getSubjectAnalyses().stream()
                        .filter(item -> subject.equals(LevelTestSubjectCode.toApi(item.getSubjectCode())))
                        .map(item -> item.getLevel())
                        .filter(Objects::nonNull)
                        .findFirst().orElse(null);
            }
        }
        JsonNode scopeData = readScopeData(session);
        return Entry.builder()
                .sessionId(session.getSessionId())
                .startedAt(session.getStartedAt())
                .gradeName(resolveGradeName(session.getGradeLevel()))
                .goal(scopeData.path("goal").asText(null))
                .scope(readScopes(scopeData).get(subject))
                .status(session.getStatus())
                .scoreRate(subjectRate(session, subject))
                .level(level)
                .build();
    }
}
