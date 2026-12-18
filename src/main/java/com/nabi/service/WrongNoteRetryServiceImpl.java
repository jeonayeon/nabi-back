
package com.nabi.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.wrongnote.WrongNoteRetryRequestDto;
import com.nabi.dto.wrongnote.WrongNoteRetryResponseDto;

import com.nabi.service.WrongNoteRetryTransactionService.RetryContext;

import lombok.RequiredArgsConstructor;

import com.nabi.client.AiGradingClient;

import com.nabi.dto.grading.AiRetryGradingRequestDto;
import com.nabi.dto.grading.AiRetryGradingResponseDto;
import com.nabi.dto.grading.AiRetryGradingResultDto;
import com.nabi.service.credit.CreditUsageService;
import lombok.extern.slf4j.Slf4j;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class WrongNoteRetryServiceImpl
        implements WrongNoteRetryService {

    private final WrongNoteRetryTransactionService
            wrongNoteRetryTransactionService;

    private final ObjectMapper objectMapper;
    
    private final AiGradingClient aiGradingClient;
    
    // AI 재채점 크레딧 처리
    private final CreditUsageService creditUsageService;

    private static final String TYPE_MULTIPLE_CHOICE =
            "MULTIPLE_CHOICE";

    private static final String TYPE_SHORT_ANSWER =
            "SHORT_ANSWER";

    private static final String TYPE_ESSAY =
            "ESSAY";

    // ========================================
    // 1. 오답노트 재풀이 및 채점
    // ========================================
    @Override
    public WrongNoteRetryResponseDto retry(
            Long memberId,
            Long wrongNoteId,
            WrongNoteRetryRequestDto request
    ) {

        // 1-1. 재풀이 사전 검증 및 채점 정보 조회
        RetryContext context =
                wrongNoteRetryTransactionService.prepareRetry(
                        memberId,
                        wrongNoteId,
                        request
                );

        // 1-2. 문제 유형별 채점
        switch (context.getQuestionType()) {

            case TYPE_MULTIPLE_CHOICE:

                return gradeMultipleChoice(context);

            case TYPE_SHORT_ANSWER:

                return gradeShortAnswer(context);

            case TYPE_ESSAY:

                return gradeEssay(context);

            default:

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "재풀이를 지원하지 않는 문제 유형입니다."
                );
        }
    }

    // ========================================
    // 2. 객관식 자체 채점
    // ========================================
    private WrongNoteRetryResponseDto gradeMultipleChoice(
            RetryContext context
    ) {

        // 2-1. 문제 스냅샷 조회
        JsonNode snapshot = parseSnapshot(
                context.getQuestionSnapshot()
        );

        // 2-2. 객관식 보기 조회
        JsonNode choices = snapshot.get("choices");

        if (choices == null
                || !choices.isArray()
                || choices.size() < 2) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "객관식 보기 정보가 올바르지 않습니다."
            );
        }

        // 2-3. 학생 제출 답안 조회
        String studentAnswer =
                context.getStudentAnswer().trim();

        // 2-4. 기존 정답 조회
        String correctAnswer =
                context.getCorrectAnswer().trim();

        // 2-5. 학생이 실제 존재하는 보기를 선택했는지 확인
        if (!containsChoice(choices, studentAnswer)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "올바른 보기 번호를 선택해 주세요."
            );
        }

        // 2-6. 기존 정답이 실제 보기 번호인지 확인
        if (!containsChoice(choices, correctAnswer)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "저장된 객관식 정답 정보가 올바르지 않습니다."
            );
        }

        // 2-7. 정오답 판별
        boolean isCorrect =
                correctAnswer.equals(studentAnswer);

        // 2-8. 채점 피드백 생성
        String feedback = isCorrect

                ? "정답을 올바르게 선택했습니다."

                : "선택한 답안이 정답과 일치하지 않습니다. "
                  + "해설을 참고하여 다시 학습해 보세요.";

        // 2-9. 재풀이 결과 DB 반영
        return wrongNoteRetryTransactionService.completeRetry(
                context,
                isCorrect,
                feedback
        );
    }

	 // ========================================
	 // 3. 단답형 재채점
	 // ========================================
	 private WrongNoteRetryResponseDto gradeShortAnswer(
	         RetryContext context
	 ) {
	
	     return gradeWithAi(context);
	 }

	// ========================================
	// 4. 서술형 재채점
	// ========================================
	private WrongNoteRetryResponseDto gradeEssay(
	        RetryContext context
	) {

	    return gradeWithAi(context);
	}


	// ========================================
	// 5. 객관식 보기 번호 존재 여부
	// ========================================
	private boolean containsChoice(
	        JsonNode choices,
	        String answer
	) {

	    if (answer == null || answer.isBlank()) {
	        return false;
	    }

	    for (JsonNode choice : choices) {

	        // 기존 문제풀이 선택지 번호
	        JsonNode no = choice.get("no");

	        // 레벨테스트 선택지 번호
	        if (no == null || no.isNull()) {
	            no = choice.get("value");
	        }

	        if (no == null || no.isNull()) {
	            continue;
	        }

	        if (!no.isIntegralNumber()
	                && !no.isTextual()) {

	            continue;
	        }

	        String choiceNo = no.asText().trim();

	        if (choiceNo.equals(answer.trim())) {
	            return true;
	        }
	    }

	    return false;
	}


    // ========================================
    // 6. 문제 스냅샷 JSON 변환
    // ========================================
    private JsonNode parseSnapshot(String snapshot) {

        if (snapshot == null || snapshot.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "재풀이 문제 정보가 존재하지 않습니다."
            );
        }

        try {

            JsonNode node = objectMapper.readTree(snapshot);

            if (node == null || !node.isObject()) {

                throw new IllegalArgumentException(
                        "올바르지 않은 문제 스냅샷입니다."
                );
            }

            return node;

        } catch (Exception e) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "재풀이 문제 정보를 변환하지 못했습니다.",
                    e
            );
        }
    }
    


	private WrongNoteRetryResponseDto gradeWithAi(
	        RetryContext context
	) {
	
	    // 7-1. 기존 문제 스냅샷 조회
	    JsonNode snapshot = parseSnapshot(
	            context.getQuestionSnapshot()
	    );
	
	    // 7-2. AI 재풀이 요청 DTO 생성
	    AiRetryGradingRequestDto aiRequest =
	            AiRetryGradingRequestDto.builder()
	                    .wrongNoteId(context.getWrongNoteId())
	                    .questionId(context.getQuestionId())
	                    .subjectCode(context.getSubjectCode())
	                    .questionType(context.getQuestionType())
	                    .questionText(getText(snapshot, "questionText"))
	                    .passage(getText(snapshot, "passage"))
	                    .commonPassage(getText(snapshot, "commonPassage"))
	                    .correctAnswer(context.getCorrectAnswer())
	                    .explanation(context.getExplanation())
	                    .studentAnswer(context.getStudentAnswer())
	                    .studentSolution(context.getStudentSolution())
	                    .build();
	
	    // 7-3. AI 재채점 크레딧 선차감
	    String creditRequestKey =
	            wrongNoteRetryTransactionService
	                    .reserveAiRetry(context);
	
	    try {
	
	        // 7-4. Python AI 재풀이 채점 요청
	        AiRetryGradingResponseDto aiResponse =
	                aiGradingClient.gradeRetry(aiRequest);
	
	        // 7-5. AI 응답 검증
	        if (aiResponse == null
	                || aiResponse.getResult() == null) {
	
	            throw new ResponseStatusException(
	                    HttpStatus.BAD_GATEWAY,
	                    "AI 재채점 결과가 존재하지 않습니다."
	            );
	        }
	
	        // 7-6. AI 응답 대상 일치 여부 확인
	        if (!Objects.equals(
	                    aiResponse.getWrongNoteId(),
	                    context.getWrongNoteId()
	                )
	                || !Objects.equals(
	                    aiResponse.getQuestionId(),
	                    context.getQuestionId()
	                )) {
	
	            throw new ResponseStatusException(
	                    HttpStatus.BAD_GATEWAY,
	                    "AI 재채점 대상 정보가 일치하지 않습니다."
	            );
	        }
	
	        AiRetryGradingResultDto result =
	                aiResponse.getResult();
	
	        // 7-7. 채점 불가 처리
	        if ("UNGRADABLE".equals(result.getStatus())) {
	
	            throw new ResponseStatusException(
	                    HttpStatus.UNPROCESSABLE_ENTITY,
	                    "현재 문제를 정확하게 채점할 수 없습니다. "
	                    + "재풀이 횟수는 차감되지 않았습니다."
	            );
	        }
	
	        // 7-8. AI 채점 실패 처리
	        if ("FAILED".equals(result.getStatus())) {
	
	            throw new ResponseStatusException(
	                    HttpStatus.BAD_GATEWAY,
	                    "AI 재풀이 채점에 실패했습니다. "
	                    + "재풀이 횟수는 차감되지 않았습니다."
	            );
	        }
	
	        // 7-9. 정상 채점 결과 검증
	        if (!Boolean.TRUE.equals(aiResponse.getSuccess())
	                || !"SUCCESS".equals(result.getStatus())
	                || result.getIsCorrect() == null) {
	
	            throw new ResponseStatusException(
	                    HttpStatus.BAD_GATEWAY,
	                    "AI 재풀이 채점 결과가 올바르지 않습니다."
	            );
	        }
	
	        // 7-10. 정오답 여부 및 피드백 확인
	        boolean isCorrect =
	                Boolean.TRUE.equals(result.getIsCorrect());
	
	        String feedback = result.getFeedback();
	
	        // 7-11. 재풀이 결과 저장 및 크레딧 확정
	        return wrongNoteRetryTransactionService.completeRetry(
	                context,
	                isCorrect,
	                feedback,
	                creditRequestKey
	        );
	
	    } catch (RuntimeException e) {
	
	        // 7-12. AI 재채점 실패 시 크레딧 복구
	        try {
	
	            creditUsageService.refund(
	                    context.getMemberId(),
	                    creditRequestKey
	            );
	
	        } catch (RuntimeException refundError) {
	
	            // 기존 오류 유지 및 복구 실패 로그 기록
	            e.addSuppressed(refundError);
	
	            log.error(
	                    "AI 재채점 크레딧 복구 실패: "
	                    + "memberId={}, wrongNoteId={}, requestKey={}",
	                    context.getMemberId(),
	                    context.getWrongNoteId(),
	                    creditRequestKey,
	                    refundError
	            );
	        }
	
	        throw e;
	    }
	}



	// ========================================
	// 8. JSON 문자열 필드 추출
	// ========================================
	private String getText(
	        JsonNode node,
	        String fieldName
	) {

	    if (node == null) {
	        return null;
	    }

	    JsonNode value = node.get(fieldName);

	    if (value == null
	            || value.isNull()
	            || !value.isTextual()) {

	        return null;
	    }

	    return value.asText();
	}
}
