
package com.nabi.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.client.AiGradingClient;
import com.nabi.dto.grading.AiGradingRequestDto;
import com.nabi.dto.grading.AiGradingResponseDto;
import com.nabi.dto.grading.GradingRequestDto;
import com.nabi.dto.grading.GradingResponseDto;
import com.nabi.dto.grading.GradingStartContextDto;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.UUID;

import com.nabi.dto.grading.AiGradingUsageDto;
import com.nabi.service.aiLog.AiLogService;

@Slf4j
@Service
@RequiredArgsConstructor
public class GradingServiceImpl implements GradingService {

	private final GradingTransactionService
    gradingTransactionService;

	private final AiGradingClient aiGradingClient;
	
	//AI 호출 사용량 저장
	private final AiLogService aiLogService;

    // ========================================
    // 1. AI 채점 요청 처리
    // ========================================
    @Override
    public GradingResponseDto grade(
            Long memberId,
            Long submissionId,
            GradingRequestDto request
    ) {

        // 1-1. 채점 요청 검증
        validateRequest(request);

        // 1-2. 채점 시작 트랜잭션
        GradingStartContextDto context =
                gradingTransactionService.startGrading(
                        memberId,
                        submissionId,
                        request.getRequestKey()
                );

        // 1-3. 기존 채점 요청이면 AI 호출 생략
        if (!Boolean.TRUE.equals(context.getCallRequired())) {

            log.info(
                    "기존 채점 요청 반환: submissionId={}, attemptId={}, status={}",
                    context.getSubmissionId(),
                    context.getAttemptId(),
                    context.getStatus()
            );

            return buildResponse(
                    context,
                    context.getStatus(),
                    context.getMessage()
            );
        }

        try {

            // ========================================
            // 2. Python AI 채점 API 호출
            // ========================================
            AiGradingRequestDto aiRequest = context.getAiRequest();

            if (aiRequest == null) {
                throw new IllegalStateException(
                        "AI 채점 요청 데이터가 존재하지 않습니다."
                );
            }

            // AI 채점 요청 시작 시간
            long aiStartTime = System.nanoTime();

            // Python AI 채점 API 호출
            AiGradingResponseDto aiResponse =
                    aiGradingClient.grade(aiRequest);

            // AI 채점 API 응답 시간 (초)
            double elapsedSeconds =
                    (System.nanoTime() - aiStartTime)
                    / 1_000_000_000.0;

            // ========================================
            // 3. AI 채점 성공 여부 검증
            // ========================================
            if (aiResponse == null
                    || !Boolean.TRUE.equals(aiResponse.getSuccess())) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "AI 채점이 정상적으로 완료되지 않았습니다."
                );
            }
            
            // AI 채점 토큰 및 비용 저장
            saveGradingUsage(
                context,
                aiResponse,
                elapsedSeconds
            );

            // ========================================
            // 4. 채점 결과 DB 저장
            // ========================================
            gradingTransactionService.completeGrading(
                    context,
                    aiResponse
            );

            log.info(
                    "AI 채점 완료: submissionId={}, attemptId={}",
                    context.getSubmissionId(),
                    context.getAttemptId()
            );

        } catch (ResponseStatusException e) {

            // AI 통신 및 응답 검증 오류
            handleGradingFailure(context);

            throw e;

        } catch (Exception e) {

            // 기타 내부 처리 및 DB 저장 오류
            handleGradingFailure(context);

            log.error(
                    "AI 채점 처리 오류: submissionId={}, attemptId={}",
                    context.getSubmissionId(),
                    context.getAttemptId(),
                    e
            );

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "AI 채점 처리 중 오류가 발생했습니다.",
                    e
            );
        }

        // ========================================
        // 5. 최종 채점 성공 응답 반환
        // ========================================
        return buildResponse(
                context,
                "SUCCESS",
                "AI 채점이 완료되었습니다."
        );
    }

    // ========================================
    // 6. 채점 요청 검증
    // ========================================
    private void validateRequest(GradingRequestDto request) {

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "채점 요청 정보가 존재하지 않습니다."
            );
        }

        if (request.getRequestKey() == null
                || request.getRequestKey().isBlank()
                || request.getRequestKey().length() > 100) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "채점 요청 식별값이 올바르지 않습니다."
            );
        }
    }

    // ========================================
    // 7. 채점 실패 처리
    // ========================================
    private void handleGradingFailure(
            GradingStartContextDto context
    ) {

        try {

            gradingTransactionService.failGrading(context);

        } catch (Exception e) {

            // 실패 상태 복구 오류 기록
            log.error(
                    "채점 실패 상태 복구 오류: submissionId={}, attemptId={}",
                    context.getSubmissionId(),
                    context.getAttemptId(),
                    e
            );

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "채점 상태 복구에 실패했습니다. 상태 확인이 필요합니다.",
                    e
            );
        }
    }

    // ========================================
    // 8. React 반환용 응답 DTO 생성
    // ========================================
    private GradingResponseDto buildResponse(
            GradingStartContextDto context,
            String status,
            String message
    ) {

        boolean completed = "SUCCESS".equals(status);
        boolean failed = "FAILED".equals(status);

        boolean processing =
                "PROCESSING".equals(status)
                || "PENDING".equals(status);

        return GradingResponseDto.builder()
                .submissionId(context.getSubmissionId())
                .attemptId(context.getAttemptId())
                .success(completed || processing)
                .status(status)
                .newAttempt(context.getNewAttempt())
                .completed(completed)
                .canViewResult(completed)
                .canRetry(failed)
                .message(message)
                .build();
    }
 // ========================================
 // AI 채점 사용량 저장
 // ========================================

 private void saveGradingUsage(

     GradingStartContextDto context,
     AiGradingResponseDto response,
     double elapsedSeconds

 ) {

     AiGradingUsageDto usage = response.getUsage();

     if (usage == null) {

         log.warn(
             "AI 채점 사용량 누락 - attemptId: {}",
             context.getAttemptId()
         );

         return;
     }

     try {

         String requestId =
             "grading:"
             + context.getAttemptId()
             + ":"
             + UUID.randomUUID();

         String model =
             usage.getModel() == null
                 ? "unknown"
                 : usage.getModel();

         aiLogService.recordUsage(

             context.getMemberId(),

             "AI_GRADING",

             requestId,

             model,

             usage.getInputTokens(),

             usage.getOutputTokens(),

             elapsedSeconds

         );

     } catch (Exception e) {

         // 로그 저장 실패가 채점에 영향을 주지 않도록 처리
         log.error(
             "AI 채점 사용량 저장 실패 - attemptId: {}",
             context.getAttemptId(),
             e
         );
     }
 }

}
