package com.nabi.service.credit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class RecognitionCreditService {

    private final CreditUsageService creditUsageService;

    // DB에 등록된 인식 크레딧 정책
    private static final String BASE =
            "AI_RECOGNITION_BASE";

    private static final String QUESTION =
            "AI_RECOGNITION_QUESTION";


    // ========================================
    // 1. 인식 요청 시 기본 크레딧 선차감
    // ========================================

    public void reserveBase(
            Long memberId,
            Long jobId) {

        creditUsageService.reserveInTransaction(
                memberId,
                BASE,
                1,
                makeBaseRequestKey(jobId)
        );
    }


    // ========================================
    // 2. 인식 결과 정상 저장 시 기본 비용 확정
    // ========================================

    public void completeBase(
            Long memberId,
            Long jobId) {

        creditUsageService.completeInTransaction(
                memberId,
                makeBaseRequestKey(jobId)
        );
    }


    // ========================================
    // 3. 실제 인식 문항 수에 따른 추가 차감
    // ========================================

    public void chargeQuestions(
            Long memberId,
            Long jobId,
            int questionCount) {

        if (questionCount <= 0) {

            throw new IllegalArgumentException(
                    "인식 문항 수가 올바르지 않습니다."
            );
        }

        String requestKey =
                makeQuestionRequestKey(jobId);

        // 문항 수에 따른 크레딧 차감
        creditUsageService.reserveInTransaction(
                memberId,
                QUESTION,
                questionCount,
                requestKey
        );

        // 문항별 비용 차감 확정
        creditUsageService.completeInTransaction(
                memberId,
                requestKey
        );
    }


    // ========================================
    // 4. 인식 실패 시 기본 크레딧 환불
    // ========================================

    public void refundBase(
            Long memberId,
            Long jobId) {

        creditUsageService.refundInTransaction(
                memberId,
                makeBaseRequestKey(jobId)
        );
    }


    // ========================================
    // 5. 인식 기본 비용 요청 식별키
    // ========================================

    private String makeBaseRequestKey(Long jobId) {

        return "RECOGNITION:"
                + jobId
                + ":BASE";
    }


    // ========================================
    // 6. 인식 문항별 비용 요청 식별키
    // ========================================

    private String makeQuestionRequestKey(Long jobId) {

        return "RECOGNITION:"
                + jobId
                + ":QUESTION";
    }
}