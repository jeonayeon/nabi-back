package com.nabi.service.credit;

import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.grading.AiGradingQuestionDto;
import com.nabi.dto.grading.AiGradingRequestDto;
import com.nabi.dto.grading.AiGradingResponseDto;
import com.nabi.dto.grading.AiGradingResultDto;
import com.nabi.dto.grading.GradingStartContextDto;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class GradingCreditService {

    private final CreditUsageService creditUsageService;

    // 신규 채점 크레딧 정책
    private static final String BASE =
            "AI_GRADING_BASE";

    private static final String QUESTION =
            "AI_GRADING_QUESTION";


    // ========================================
    // 1. 채점 기본 및 문항별 크레딧 선차감
    // ========================================

    public void reserveCredits(
            Long memberId,
            AiGradingRequestDto request) {

        // 채점 대상 문항 존재 여부 검증
        if (request.getQuestions() == null
                || request.getQuestions().isEmpty()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "채점할 문항이 존재하지 않습니다."
            );
        }


        // 채점 기본 크레딧 선차감
        creditUsageService.reserveInTransaction(
                memberId,
                BASE,
                1,
                makeBaseRequestKey(request.getAttemptId())
        );


        // 전체 채점 대상 문항 크레딧 선차감
        for (AiGradingQuestionDto question :
                request.getQuestions()) {

            // 문항 유형 검증
            validateQuestionType(
                    question.getQuestionType()
            );

            // 문항별 고유 요청 식별키
            String requestKey =
                    makeQuestionRequestKey(
                            request.getAttemptId(),
                            question.getQuestionId()
                    );

            // 과목 및 문항 유형과 관계없이
            // 동일한 문항별 크레딧 차감
            creditUsageService.reserveInTransaction(
                    memberId,
                    QUESTION,
                    1,
                    requestKey
            );
        }
    }


    // ========================================
    // 2. 채점 성공 시 크레딧 확정 및 환불
    // ========================================

    public void completeCredits(
            GradingStartContextDto context,
            AiGradingResponseDto response) {

        Map<Long, AiGradingResultDto> resultMap =
                new HashMap<>();

        // 정상 채점 문항 수
        int successCount = 0;


        // 채점 결과 문항별 매핑
        for (AiGradingResultDto result :
                response.getResults()) {

            resultMap.put(
                    result.getQuestionId(),
                    result
            );
        }


        // 문항별 차감 확정 또는 환불
        for (AiGradingQuestionDto question :
                context.getAiRequest().getQuestions()) {

            AiGradingResultDto result =
                    resultMap.get(
                            question.getQuestionId()
                    );


            // 채점 결과 누락 검증
            if (result == null) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "크레딧 처리 대상 채점 결과가 없습니다."
                );
            }


            String requestKey =
                    makeQuestionRequestKey(
                            context.getAttemptId(),
                            question.getQuestionId()
                    );


            // 정상 채점 문항
            if ("SUCCESS".equals(result.getStatus())) {

                creditUsageService.completeInTransaction(
                        context.getMemberId(),
                        requestKey
                );

                successCount++;


            // 채점 불가 문항
            } else if ("UNGRADABLE".equals(
                    result.getStatus())) {

                creditUsageService.refundInTransaction(
                        context.getMemberId(),
                        requestKey
                );


            // 비정상 채점 상태
            } else {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "정상적으로 처리할 수 없는 채점 상태입니다."
                );
            }
        }


        // 채점 기본 비용 요청 식별키
        String baseRequestKey =
                makeBaseRequestKey(
                        context.getAttemptId()
                );


        // 정상 채점 문항이 하나 이상이면 기본 비용 확정
        if (successCount > 0) {

            creditUsageService.completeInTransaction(
                    context.getMemberId(),
                    baseRequestKey
            );


        // 전체 문항 채점 불가 시 기본 비용도 환불
        } else {

            creditUsageService.refundInTransaction(
                    context.getMemberId(),
                    baseRequestKey
            );
        }
    }


    // ========================================
    // 3. 채점 실패 시 전체 크레딧 환불
    // ========================================

    public void refundCredits(
            GradingStartContextDto context) {

        // 기본 크레딧 환불
        creditUsageService.refundInTransaction(
                context.getMemberId(),
                makeBaseRequestKey(
                        context.getAttemptId()
                )
        );


        // 전체 문항별 크레딧 환불
        for (AiGradingQuestionDto question :
                context.getAiRequest().getQuestions()) {

            String requestKey =
                    makeQuestionRequestKey(
                            context.getAttemptId(),
                            question.getQuestionId()
                    );

            creditUsageService.refundInTransaction(
                    context.getMemberId(),
                    requestKey
            );
        }
    }


    // ========================================
    // 4. 채점 문항 유형 검증
    // ========================================

    private void validateQuestionType(
            String questionType) {

        if ("MULTIPLE_CHOICE".equals(questionType)
                || "SHORT_ANSWER".equals(questionType)
                || "ESSAY".equals(questionType)) {

            return;
        }

        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "문항 유형을 확인한 후 채점해 주세요."
        );
    }


    // ========================================
    // 5. 채점 기본 비용 요청 식별키
    // ========================================

    private String makeBaseRequestKey(
            Long attemptId) {

        return "GRADING:"
                + attemptId
                + ":BASE";
    }


    // ========================================
    // 6. 채점 문항별 요청 식별키
    // ========================================

    private String makeQuestionRequestKey(
            Long attemptId,
            Long questionId) {

        return "GRADING:"
                + attemptId
                + ":"
                + questionId;
    }
}