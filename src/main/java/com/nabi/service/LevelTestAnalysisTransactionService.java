
package com.nabi.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.leveltest.LevelTestAnalysisRequestDto;
import com.nabi.dto.leveltest.LevelTestAnalysisRequestDto.QuestionResult;
import com.nabi.dto.leveltest.LevelTestAnalysisResponseDto;
import com.nabi.dto.leveltest.LevelTestAnalysisResponseDto.AnalysisResult;
import com.nabi.dto.leveltest.LevelTestSubmitResponseDto.ScoreSummary;

import com.nabi.entity.LevelTestSession;
import com.nabi.entity.LevelTestSessionQuestion;
import com.nabi.entity.LevelTestAnswer;
import com.nabi.entity.Question;
import com.nabi.entity.Member;

import com.nabi.repository.LevelTestSessionRepository;
import com.nabi.repository.LevelTestSessionQuestionRepository;
import com.nabi.repository.LevelTestAnswerRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.util.LevelTestSubjectCode;

import com.nabi.service.credit.CreditUsageService;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LevelTestAnalysisTransactionService {

    private final LevelTestSessionRepository
            sessionRepository;

    private final LevelTestSessionQuestionRepository
            sessionQuestionRepository;

    private final LevelTestAnswerRepository
            answerRepository;

    private final ObjectMapper objectMapper;
    
    // 회원 잠금 및 크레딧 처리
    private final MemberRepository memberRepository;
    private final CreditUsageService creditUsageService;


    // 학년 코드
    private static final Map<Integer, String> GRADE_NAMES =
            Map.of(
                    7, "중1",
                    8, "중2",
                    9, "중3",
                    10, "고1",
                    11, "고2",
                    12, "고3"
            );


    // AI 학습 수준 검증 기준
    private static final Set<String> VALID_LEVELS =
            Set.of(
                    "기초 보완",
                    "기본",
                    "중급",
                    "심화",
                    "판단 보류"
            );


    // ========================================
    // 분석 준비 결과
    // ========================================

    @Getter
    @AllArgsConstructor
    public static class AnalysisPreparation {

        private final LevelTestAnalysisRequestDto request;

        private final LevelTestAnalysisResponseDto
                existingResponse;
        
        // 크레딧 요청 식별키
        // 최초 무료 분석이면 null
        private final String creditRequestKey;
    }


    // ========================================
    // 1. AI 분석 준비
    // ========================================
	@Transactional
	public AnalysisPreparation prepareAnalysis(
	        Long memberId,
	        Long sessionId
	) {
	
	    // 1-1. 회원 쓰기 잠금
	    Member member = memberRepository
	            .findByIdForUpdate(memberId)
	            .orElseThrow(() -> new ResponseStatusException(
	                    HttpStatus.NOT_FOUND,
	                    "회원 정보를 찾을 수 없습니다."
	            ));
	
	    // 1-2. 레벨테스트 세션 쓰기 잠금
	    LevelTestSession session =
	            getLockedSession(memberId, sessionId);
	
	    // 1-3. 이미 분석이 완료된 경우
	    // 기존 결과 무료 반환
	    if ("COMPLETED".equals(session.getStatus())) {
	
	        return new AnalysisPreparation(
	                null,
	                buildSavedResponse(session),
	                null
	        );
	    }
	
	    // 1-4. 회원 상태 확인
	    if (!"ACTIVE".equals(member.getStatus())) {
	
	        throw new ResponseStatusException(
	                HttpStatus.FORBIDDEN,
	                "이용할 수 없는 회원 상태입니다."
	        );
	    }
	
	    // 1-5. 동일 세션 중복 AI 호출 방지
	    if ("ANALYZING".equals(session.getStatus())) {
	
	        throw new ResponseStatusException(
	                HttpStatus.CONFLICT,
	                "이미 AI 학습 분석이 진행 중입니다."
	        );
	    }
	
	    // 1-6. 채점 완료 상태 확인
	    if (!"SUBMITTED".equals(session.getStatus())) {
	
	        throw new ResponseStatusException(
	                HttpStatus.CONFLICT,
	                "레벨테스트 제출 후 분석할 수 있습니다."
	        );
	    }
	
	    // 1-7. 회원별 동시 분석 요청 방지
	    boolean analyzing =
	            sessionRepository.existsByMember_MemberIdAndStatus(
	                    memberId,
	                    "ANALYZING"
	            );
	
	    if (analyzing) {
	
	        throw new ResponseStatusException(
	                HttpStatus.CONFLICT,
	                "다른 레벨테스트의 AI 분석이 진행 중입니다."
	        );
	    }
	
	    // 1-8. 기존 AI 분석 완료 이력 확인
	    boolean hasCompletedAnalysis =
	            sessionRepository
	                    .existsByMember_MemberIdAndStatusAndCompletedAtIsNotNull(
	                            memberId,
	                            "COMPLETED"
	                    );
	
	    // 1-9. DB 채점 데이터로 분석 요청 구성
	    LevelTestAnalysisRequestDto request =
	            buildAnalysisRequest(session, memberId);
	
	    // 1-10. 최초 무료 분석 여부에 따른 크레딧 처리
	    String creditRequestKey = null;
	
	    if (hasCompletedAnalysis) {
	
	        creditRequestKey =
	                "LEVEL_TEST:"
	                + sessionId
	                + ":"
	                + UUID.randomUUID().toString();
	
	        // 두 번째 분석부터 15C 선차감
	        creditUsageService.reserveInTransaction(
	                memberId,
	                "AI_LEVEL_TEST_ANALYSIS",
	                1,
	                creditRequestKey
	        );
	    }
	
	    // 1-11. AI 분석 중 상태로 변경
	    session.setStatus("ANALYZING");
	
	    sessionRepository.saveAndFlush(session);
	
	    // 1-12. 분석 준비 결과 반환
	    return new AnalysisPreparation(
	            request,
	            null,
	            creditRequestKey
	    );
	}



    // ========================================
    // 2. AI 분석 요청 데이터 구성
    // ========================================

    private LevelTestAnalysisRequestDto buildAnalysisRequest(
            LevelTestSession session,
            Long memberId
    ) {

        Long sessionId = session.getSessionId();


        // 2-1. 기존 채점 결과 조회
        ScoreSummary score = readJson(
                session.getScore(),
                new TypeReference<ScoreSummary>() {}
        );


        // 2-2. 응시 과목 정보 조회
        List<String> subjects = readJson(
                session.getSubjectsJson(),
                new TypeReference<List<String>>() {}
        );


        // 2-3. 학습 목표 조회
        Map<String, Object> scopeData = readJson(
                session.getScopeJson(),
                new TypeReference<Map<String, Object>>() {}
        );

        Object goalValue = scopeData.get("goal");

        String goal = goalValue == null
                ? "UNDECIDED"
                : goalValue.toString();


        // 2-4. 출제 문항 조회
        List<LevelTestSessionQuestion> sessionQuestions =
                sessionQuestionRepository
                        .findSessionQuestions(
                                sessionId,
                                memberId
                        );

        if (sessionQuestions.isEmpty()) {

            throw new IllegalStateException(
                    "분석할 출제 문항이 없습니다."
            );
        }


        // 2-5. 학생 채점 답안 조회
        List<LevelTestAnswer> answers =
                answerRepository
                        .findBySessionQuestion_Session_SessionId(
                                sessionId
                        );


        // 2-6. 문항별 답안 Map 구성
        Map<Long, LevelTestAnswer> answerMap =
                new HashMap<>();

        for (LevelTestAnswer answer : answers) {

            Long questionId =
                    answer.getSessionQuestion()
                            .getSessionQuestionId();

            if (answerMap.putIfAbsent(
                    questionId,
                    answer
            ) != null) {

                throw new IllegalStateException(
                        "동일 문항에 중복 답안이 존재합니다."
                );
            }
        }


        // 2-7. 문항별 분석 정보 구성
        List<QuestionResult> questionResults =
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

            String unitName =
                    question.getUnitName();

            if (unitName == null || unitName.isBlank()) {

                unitName = "미분류 단원";
            }

            QuestionResult result =
                    QuestionResult.builder()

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

                            .build();

            questionResults.add(result);
        }


        // 2-8. 전체 분석 요청 DTO 반환
        return LevelTestAnalysisRequestDto.builder()

                .sessionId(sessionId)

                .gradeLevel(
                        session.getGradeLevel()
                )

                .gradeName(
                        GRADE_NAMES.getOrDefault(
                                session.getGradeLevel(),
                                "학년 미분류"
                        )
                )

                .goal(goal)

                .subjects(subjects)

                .totalQuestionCount(
                        score.getTotalQuestionCount()
                )

                .correctCount(
                        score.getCorrectCount()
                )

                .wrongCount(
                        score.getWrongCount()
                )

                .answeredCount(
                        score.getAnsweredCount()
                )

                .unknownCount(
                        score.getUnknownCount()
                )

                .unansweredCount(
                        score.getUnansweredCount()
                )

                .scoreRate(
                        score.getScoreRate()
                )

                .questions(questionResults)

                .build();
    }


    // ========================================
    // 3. 문항별 응답 상태 구분
    // ========================================

    private String getAnswerStatus(
            LevelTestAnswer answer
    ) {

        // 답안 행이 없으면 미응답
        if (answer == null
                || answer.getStudentAnswer() == null) {

            return "UNANSWERED";
        }

        // 모르겠어요 선택
        if ("UNKNOWN".equals(
                answer.getStudentAnswer()
        )) {

            return "UNKNOWN";
        }

        // 채점 결과가 없으면 분석 중단
        if (answer.getIsCorrect() == null) {

            throw new IllegalStateException(
                    "채점되지 않은 답안이 존재합니다."
            );
        }

        // Java 채점 결과 그대로 활용
        return Boolean.TRUE.equals(
                answer.getIsCorrect()
        )
                ? "CORRECT"
                : "WRONG";
    }


    // ========================================
    // 4. AI 분석 결과 저장
    // ========================================
	@Transactional
	public LevelTestAnalysisResponseDto completeAnalysis(
	        Long memberId,
	        Long sessionId,
	        LevelTestAnalysisResponseDto response,
	        String creditRequestKey
	) {
	
	    // 회원 쓰기 잠금
	    memberRepository.findByIdForUpdate(memberId)
	            .orElseThrow(() -> new ResponseStatusException(
	                    HttpStatus.NOT_FOUND,
	                    "회원 정보를 찾을 수 없습니다."
	            ));
	
	    // 레벨테스트 세션 쓰기 잠금
	    LevelTestSession session =
	            getLockedSession(memberId, sessionId);
	
	    // 이미 완료된 경우 기존 결과 반환
	    if ("COMPLETED".equals(session.getStatus())) {
	
	        return buildSavedResponse(session);
	    }
	
	    // 분석 상태 검증
	    if (!"ANALYZING".equals(session.getStatus())) {
	
	        throw new ResponseStatusException(
	                HttpStatus.CONFLICT,
	                "AI 분석을 저장할 수 없는 상태입니다."
	        );
	    }
	
	    // AI 분석 응답 검증
	    validateAnalysisResponse(
	            session,
	            response
	    );
	
	    // 분석 결과 JSON 저장
	    session.setAnalysis(
	            writeJson(response.getAnalysis())
	    );
	
	    LocalDateTime now =
	            LocalDateTime.now();
	
	    session.setAnalyzedAt(now);
	
	    session.setCompletedAt(now);
	
	    session.setStatus("COMPLETED");
	
	    sessionRepository.saveAndFlush(session);
	
	    // 유료 AI 분석 크레딧 차감 확정
	    if (creditRequestKey != null) {
	
	        creditUsageService.completeInTransaction(
	                memberId,
	                creditRequestKey
	        );
	    }
	
	    return buildSavedResponse(session);
	}



    // ========================================
    // 5. AI 분석 결과 기본 검증
    // ========================================

    private void validateAnalysisResponse(
            LevelTestSession session,
            LevelTestAnalysisResponseDto response
    ) {

        if (response == null
                || !Boolean.TRUE.equals(
                        response.getSuccess()
                )
                || !session.getSessionId()
                        .equals(response.getSessionId())
                || response.getAnalysis() == null) {

            throw new IllegalStateException(
                    "AI 분석 응답이 올바르지 않습니다."
            );
        }

        AnalysisResult analysis =
                response.getAnalysis();

        if (analysis.getOverallLevel() == null
                || !VALID_LEVELS.contains(
                        analysis.getOverallLevel()
                )) {

            throw new IllegalStateException(
                    "AI 학습 수준 값이 올바르지 않습니다."
            );
        }

        if (analysis.getSubjectAnalyses() == null
                || analysis.getRecommendations() == null
                || analysis.getSummary() == null
                || analysis.getSummary().isBlank()) {

            throw new IllegalStateException(
                    "AI 분석 필수 데이터가 누락되었습니다."
            );
        }

        List<String> subjects = readJson(
                session.getSubjectsJson(),
                new TypeReference<List<String>>() {}
        );

        Set<String> analyzedSubjects =
                new HashSet<>();

        for (
            LevelTestAnalysisResponseDto.SubjectAnalysis item :
            analysis.getSubjectAnalyses()
        ) {

            if (item == null
                    || item.getSubjectCode() == null
                    || !analyzedSubjects.add(
                            item.getSubjectCode()
                    )) {

                throw new IllegalStateException(
                        "AI 분석 과목 정보가 중복되거나 누락되었습니다."
                );
            }

            if (item.getLevel() == null
                    || !VALID_LEVELS.contains(
                            item.getLevel()
                    )) {

                throw new IllegalStateException(
                        "과목별 학습 수준이 올바르지 않습니다."
                );
            }
        }

        if (!analyzedSubjects.equals(
                new HashSet<>(subjects)
        )) {

            throw new IllegalStateException(
                    "응시 과목과 분석 과목이 일치하지 않습니다."
            );
        }

        if (analysis.getRecommendations().size() > 5) {

            throw new IllegalStateException(
                    "학습 추천 개수를 초과했습니다."
            );
        }
    }


    // ========================================
    // 6. AI 분석 실패 시 상태 복구
    // ========================================
	@Transactional
	public void restoreSubmittedStatus(
	        Long memberId,
	        Long sessionId,
	        String creditRequestKey
	) {
	
	    // 회원 쓰기 잠금
	    memberRepository.findByIdForUpdate(memberId)
	            .orElseThrow(() -> new ResponseStatusException(
	                    HttpStatus.NOT_FOUND,
	                    "회원 정보를 찾을 수 없습니다."
	            ));
	
	    // 레벨테스트 세션 쓰기 잠금
	    LevelTestSession session =
	            getLockedSession(memberId, sessionId);
	
	    if ("ANALYZING".equals(session.getStatus())) {
	
	        // 유료 AI 분석 크레딧 복구
	        if (creditRequestKey != null) {
	
	            creditUsageService.refundInTransaction(
	                    memberId,
	                    creditRequestKey
	            );
	        }
	
	        // 기존 제출 상태로 복구
	        session.setStatus("SUBMITTED");
	
	        sessionRepository.saveAndFlush(session);
	    }
	
	    // 기존 점수 및 채점 결과는 변경하지 않음
	}



    // ========================================
    // 7. 기존 분석 결과 반환
    // ========================================

    private LevelTestAnalysisResponseDto buildSavedResponse(
            LevelTestSession session
    ) {

        AnalysisResult analysis = readJson(
                session.getAnalysis(),
                new TypeReference<AnalysisResult>() {}
        );

        return LevelTestAnalysisResponseDto.builder()

                .success(true)

                .sessionId(session.getSessionId())

                .analysis(analysis)

                .message(
                    "AI 종합 학습 분석이 완료되었습니다."
                )

                .build();
    }


    // ========================================
    // 8. 세션 조회 및 잠금
    // ========================================

    private LevelTestSession getLockedSession(
            Long memberId,
            Long sessionId
    ) {

        return sessionRepository
                .findSessionForUpdate(
                        sessionId,
                        memberId
                )
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "레벨테스트 응시 정보를 찾을 수 없습니다."
                        )
                );
    }


    // ========================================
    // 9. JSON 읽기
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

            return objectMapper.readValue(
                    json,
                    type
            );

        } catch (JsonProcessingException e) {

            throw new IllegalStateException(
                    "레벨테스트 JSON 변환에 실패했습니다.",
                    e
            );
        }
    }


    // ========================================
    // 10. JSON 저장
    // ========================================

    private String writeJson(Object value) {

        try {

            return objectMapper
                    .writeValueAsString(value);

        } catch (JsonProcessingException e) {

            throw new IllegalStateException(
                    "AI 분석 결과 JSON 저장에 실패했습니다.",
                    e
            );
        }
    }
}
