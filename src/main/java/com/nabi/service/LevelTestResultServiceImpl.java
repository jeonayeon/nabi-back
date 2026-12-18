
package com.nabi.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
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

import com.nabi.dto.leveltest.LevelTestAnalysisResponseDto.AnalysisResult;
import com.nabi.dto.leveltest.LevelTestResultResponseDto;
import com.nabi.dto.leveltest.LevelTestResultResponseDto.QuestionResult;
import com.nabi.dto.leveltest.LevelTestResultResponseDto.UnitResult;
import com.nabi.dto.leveltest.LevelTestSubmitResponseDto.ScoreSummary;
import com.nabi.dto.leveltest.LevelTestSubmitResponseDto.WeakUnit;

import com.nabi.entity.LevelTestAnswer;
import com.nabi.entity.LevelTestSession;
import com.nabi.entity.LevelTestSessionQuestion;
import com.nabi.entity.Question;
import com.nabi.util.LevelTestSubjectCode;

import com.nabi.repository.LevelTestAnswerRepository;
import com.nabi.repository.LevelTestSessionRepository;
import com.nabi.repository.LevelTestSessionQuestionRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LevelTestResultServiceImpl
        implements LevelTestResultService {

    private final LevelTestSessionRepository
            sessionRepository;

    private final LevelTestSessionQuestionRepository
            sessionQuestionRepository;

    private final LevelTestAnswerRepository
            answerRepository;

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


    // ========================================
    // 1. 레벨테스트 결과 조회
    // ========================================

    @Override
    @Transactional(readOnly = true)
    public LevelTestResultResponseDto getResult(
            Long memberId,
            Long sessionId
    ) {

        // 1-1. 본인의 응시 세션 조회
        LevelTestSession session =
                sessionRepository
                        .findBySessionIdAndMember_MemberId(
                                sessionId,
                                memberId
                        )
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "레벨테스트 결과를 찾을 수 없습니다."
                                )
                        );


        // 1-2. 제출 완료 여부 확인
        validateResultStatus(session);


        // 1-3. 기존 Java 채점 결과 조회
        ScoreSummary score = readJson(
                session.getScore(),
                new TypeReference<ScoreSummary>() {}
        );


        // 1-4. 기존 약점 단원 조회
        List<WeakUnit> weakUnits = readJson(
                session.getWeakUnits(),
                new TypeReference<List<WeakUnit>>() {}
        );


        // 1-5. AI 종합 학습 분석 조회
        AnalysisResult analysis = null;

        if (session.getAnalysis() != null
                && !session.getAnalysis().isBlank()) {

            analysis = readJson(
                    session.getAnalysis(),
                    new TypeReference<AnalysisResult>() {}
            );
        }

        if ("COMPLETED".equals(session.getStatus())
                && analysis == null) {

            throw new IllegalStateException(
                    "완료된 레벨테스트의 AI 분석 결과가 없습니다."
            );
        }


        // 1-6. 응시 과목 조회
        List<String> subjects = readJson(
                session.getSubjectsJson(),
                new TypeReference<List<String>>() {}
        );


        // 1-7. 응시 목표 및 시험 범위 조회
        Map<String, Object> scopeData = readJson(
                session.getScopeJson(),
                new TypeReference<Map<String, Object>>() {}
        );

        String goal = scopeData.get("goal") == null
                ? "UNDECIDED"
                : scopeData.get("goal").toString();

        Map<String, String> scopes = readScopes(scopeData);


        // 1-8. 실제 출제 문항 조회
        List<LevelTestSessionQuestion> sessionQuestions =
                sessionQuestionRepository
                        .findSessionQuestions(
                                sessionId,
                                memberId
                        );

        if (sessionQuestions.isEmpty()) {

            throw new IllegalStateException(
                    "출제 문항이 존재하지 않습니다."
            );
        }

        if (score.getTotalQuestionCount() == null
                || score.getTotalQuestionCount()
                        != sessionQuestions.size()) {

            throw new IllegalStateException(
                    "채점 결과와 출제 문항 수가 일치하지 않습니다."
            );
        }


        // 1-9. 학생 채점 답안 조회
        List<LevelTestAnswer> answers =
                answerRepository
                        .findBySessionQuestion_Session_SessionId(
                                sessionId
                        );

        Map<Long, LevelTestAnswer> answerMap =
                buildAnswerMap(answers);


        // 1-10. 문항별 채점 결과 구성
        List<QuestionResult> questionResults =
                buildQuestionResults(
                        sessionQuestions,
                        answerMap
                );


        // 1-11. 전체 단원별 성취도 집계
        List<UnitResult> unitResults =
                buildUnitResults(questionResults);


        // 1-12. 과목명 구성
        Map<String, String> subjectNameMap =
                new LinkedHashMap<>();

        for (QuestionResult result : questionResults) {

            subjectNameMap.putIfAbsent(
                    result.getSubjectCode(),
                    result.getSubjectName()
            );
        }

        List<String> subjectNames = subjects.stream()

                .map(code ->
                        subjectNameMap.getOrDefault(
                                code,
                                code
                        )
                )

                .collect(Collectors.toList());


        // 1-13. 실제 시험 소요 시간 계산
        Integer elapsedSeconds =
                calculateElapsedSeconds(session);


        // 1-14. 최종 결과 반환
        return LevelTestResultResponseDto.builder()

                .success(true)

                .sessionId(session.getSessionId())

                .status(session.getStatus())

                .gradeLevel(session.getGradeLevel())

                .gradeName(
                        GRADE_NAMES.getOrDefault(
                                session.getGradeLevel(),
                                "학년 미분류"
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

                .scopes(scopes)

                .timeLimitMinutes(
                        session.getTimeLimitMinutes()
                )

                .remainingSeconds(
                        session.getRemainingSeconds()
                )

                .elapsedSeconds(elapsedSeconds)

                .startedAt(session.getStartedAt())

                .submittedAt(session.getSubmittedAt())

                .analyzedAt(session.getAnalyzedAt())

                .completedAt(session.getCompletedAt())

                .score(score)

                .unitResults(unitResults)

                .questionResults(questionResults)

                .weakUnits(weakUnits)

                .analysis(analysis)

                .message(
                        analysis != null
                        ? "레벨테스트 결과를 조회했습니다."
                        : "채점 결과를 조회했습니다. AI 분석은 아직 완료되지 않았습니다."
                )

                .build();
    }


    // ========================================
    // 2. 결과 조회 가능 상태 확인
    // ========================================

    private void validateResultStatus(
            LevelTestSession session
    ) {

        String status = session.getStatus();

        if (!"SUBMITTED".equals(status)
                && !"ANALYZING".equals(status)
                && !"COMPLETED".equals(status)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "레벨테스트 제출 후 결과를 확인할 수 있습니다."
            );
        }
    }


    // ========================================
    // 3. 문항별 답안 Map 생성
    // ========================================

    private Map<Long, LevelTestAnswer> buildAnswerMap(
            List<LevelTestAnswer> answers
    ) {

        Map<Long, LevelTestAnswer> answerMap =
                new HashMap<>();

        for (LevelTestAnswer answer : answers) {

            Long sessionQuestionId =
                    answer.getSessionQuestion()
                            .getSessionQuestionId();

            if (answerMap.putIfAbsent(
                    sessionQuestionId,
                    answer
            ) != null) {

                throw new IllegalStateException(
                        "동일 문항에 중복 답안이 존재합니다."
                );
            }
        }

        return answerMap;
    }


    // ========================================
    // 4. 문항별 채점 결과 구성
    // ========================================

    private List<QuestionResult> buildQuestionResults(

            List<LevelTestSessionQuestion> sessionQuestions,

            Map<Long, LevelTestAnswer> answerMap

    ) {

        List<QuestionResult> results =
                new ArrayList<>();

        for (LevelTestSessionQuestion sessionQuestion :
                sessionQuestions) {

            Question question =
                    sessionQuestion.getQuestion();

            LevelTestAnswer answer =
                    answerMap.get(
                            sessionQuestion
                                    .getSessionQuestionId()
                    );

            String answerStatus =
                    getAnswerStatus(answer);


            // 미분류 단원 처리
            String unitName = question.getUnitName();

            if (unitName == null || unitName.isBlank()) {

                unitName = "미분류 단원";
            }


            // 학생이 실제 선택한 답안
            String studentAnswer = answer == null

                    ? null

                    : answer.getStudentAnswer();


            // 미응답 문항은 0점으로 표시
            BigDecimal questionScore =
                    answer == null
                    || answer.getScore() == null

                    ? BigDecimal.ZERO

                    : answer.getScore();


            QuestionResult result =
                    QuestionResult.builder()

                            .sessionQuestionId(
                                    sessionQuestion
                                            .getSessionQuestionId()
                            )

                            .questionId(
                                    question.getQuestionId()
                            )

                            .questionOrder(
                                    sessionQuestion
                                            .getQuestionOrder()
                            )

                            .subjectCode(
                                    LevelTestSubjectCode.toApi(
                                            question.getSubjectCode()
                                                    .getSubjectCode()
                                    )
                            )

                            .subjectName(
                                    question.getSubjectCode()
                                            .getName()
                            )

                            .unitName(unitName)

                            .difficulty(
                                    question.getDifficulty()
                            )

                            .answerStatus(answerStatus)

                            .studentAnswer(studentAnswer)

                            .isCorrect(
                                    "CORRECT".equals(answerStatus)
                            )

                            .score(questionScore)

                            .build();

            results.add(result);
        }

        return results;
    }


    // ========================================
    // 5. 문항별 답안 상태 판정
    // ========================================

    private String getAnswerStatus(
            LevelTestAnswer answer
    ) {

        // 미응답
        if (answer == null
                || answer.getStudentAnswer() == null) {

            return "UNANSWERED";
        }

        // 모르겠어요
        if ("UNKNOWN".equals(
                answer.getStudentAnswer()
        )) {

            return "UNKNOWN";
        }

        // 채점 여부 검증
        if (answer.getIsCorrect() == null) {

            throw new IllegalStateException(
                    "채점되지 않은 답안이 존재합니다."
            );
        }

        // 기존 Java 채점 결과 사용
        return Boolean.TRUE.equals(
                answer.getIsCorrect()
        )

                ? "CORRECT"

                : "WRONG";
    }


    // ========================================
    // 6. 전체 단원별 성취도 집계
    // ========================================

    private List<UnitResult> buildUnitResults(
            List<QuestionResult> questionResults
    ) {

        // 과목별 → 단원별 그룹 구성
        Map<String, Map<String, List<QuestionResult>>>
                groupedQuestions =
                        new LinkedHashMap<>();

        for (QuestionResult question : questionResults) {

            groupedQuestions

                    .computeIfAbsent(
                            question.getSubjectCode(),
                            key -> new LinkedHashMap<>()
                    )

                    .computeIfAbsent(
                            question.getUnitName(),
                            key -> new ArrayList<>()
                    )

                    .add(question);
        }


        List<UnitResult> unitResults =
                new ArrayList<>();


        // 과목별 반복
        for (Map<String, List<QuestionResult>> subjectUnits
                : groupedQuestions.values()) {


            // 단원별 반복
            for (List<QuestionResult> unitQuestions
                    : subjectUnits.values()) {

                QuestionResult first =
                        unitQuestions.get(0);

                int totalCount =
                        unitQuestions.size();

                int correctCount = 0;

                int unknownCount = 0;

                int unansweredCount = 0;


                // 단원별 응답 상태 집계
                for (QuestionResult question :
                        unitQuestions) {

                    String status =
                            question.getAnswerStatus();

                    if ("CORRECT".equals(status)) {

                        correctCount++;

                    } else if ("UNKNOWN".equals(status)) {

                        unknownCount++;

                    } else if ("UNANSWERED".equals(status)) {

                        unansweredCount++;
                    }
                }


                // 전체 오답 수
                // 일반 오답 + 모르겠어요 + 미응답
                int wrongCount =
                        totalCount - correctCount;


                // 단원별 정답률 계산
                BigDecimal correctRate =
                        calculateRate(
                                correctCount,
                                totalCount
                        );


                UnitResult result =
                        UnitResult.builder()

                                .subjectCode(
                                        first.getSubjectCode()
                                )

                                .subjectName(
                                        first.getSubjectName()
                                )

                                .unitName(
                                        first.getUnitName()
                                )

                                .totalQuestionCount(
                                        totalCount
                                )

                                .correctCount(
                                        correctCount
                                )

                                .wrongCount(
                                        wrongCount
                                )

                                .unknownCount(
                                        unknownCount
                                )

                                .unansweredCount(
                                        unansweredCount
                                )

                                .correctRate(
                                        correctRate
                                )

                                .build();

                unitResults.add(result);
            }
        }

        return unitResults;
    }


    // ========================================
    // 7. 정답률 계산
    // ========================================

    private BigDecimal calculateRate(
            int correctCount,
            int totalCount
    ) {

        if (totalCount <= 0) {

            return BigDecimal.ZERO;
        }

        return BigDecimal.valueOf(correctCount)

                .multiply(BigDecimal.valueOf(100))

                .divide(
                        BigDecimal.valueOf(totalCount),
                        2,
                        RoundingMode.HALF_UP
                );
    }


    // ========================================
    // 8. 실제 시험 소요 시간 계산
    // ========================================

    private Integer calculateElapsedSeconds(
            LevelTestSession session
    ) {

        Integer timeLimitMinutes =
                session.getTimeLimitMinutes();

        Integer remainingSeconds =
                session.getRemainingSeconds();

        // 기존 시간 정보가 없는 데이터
        if (timeLimitMinutes == null
                || remainingSeconds == null) {

            return null;
        }

        int totalSeconds =
                timeLimitMinutes * 60;

        return Math.max(
                0,
                Math.min(
                        totalSeconds,
                        totalSeconds - remainingSeconds
                )
        );
    }


    // ========================================
    // 9. 시험 범위 JSON 변환
    // ========================================

    private Map<String, String> readScopes(
            Map<String, Object> scopeData
    ) {

        Object scopes = scopeData.get("scopes");

        if (scopes == null) {

            return new LinkedHashMap<>();
        }

        return objectMapper.convertValue(

                scopes,

                new TypeReference<
                        Map<String, String>
                >() {}
        );
    }


    // ========================================
    // 10. JSON 데이터 읽기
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

            T result =
                    objectMapper.readValue(json, type);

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
}
