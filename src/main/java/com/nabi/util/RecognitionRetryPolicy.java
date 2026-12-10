
package com.nabi.util;

import com.nabi.entity.ProblemSubmission;
import com.nabi.dto.SubmittedQuestionDto;

public final class RecognitionRetryPolicy {

    // 최대 AI 인식 재검사 횟수
    public static final int MAX_RETRY_COUNT = 3;


    // 객체 생성 방지
    private RecognitionRetryPolicy() {
    }


    // ========================================
    // 1. 개별 문항 AI 재검사 가능 여부
    // ========================================

    public static boolean canRetry(

        ProblemSubmission submission,

        SubmittedQuestionDto question,

        String recognitionStatus

    ) {

        // 1-1. 필수 데이터 확인
        if (submission == null || question == null) {

            return false;
        }


        // 1-2. 입력 유형 확인
        String inputType = submission.getInputType();

        if (!"IMAGE".equals(inputType)
                && !"PDF".equals(inputType)) {

            return false;
        }


        // 1-3. 최초 인식 완료 여부
        if (!"SUCCESS".equals(recognitionStatus)) {

            return false;
        }


        // 1-4. 제출 상태 확인
        if (!"DRAFT".equals(submission.getStatus())
                || submission.getConfirmedAt() != null) {

            return false;
        }


        // 1-5. 공통 지문 재검사 제한
        if ("GROUP".equals(question.getQuestionType())) {

            return false;
        }


        // 1-6. 원본 파일 존재 여부
        if (question.getFileId() == null) {

            return false;
        }


        // 1-7. 사용자 확인 완료 여부
        if (question.getReviewedAt() != null) {

            return false;
        }


        // 1-8. 확인 필요 문항 여부
        if (!Boolean.TRUE.equals(
                question.getNeedsReview())) {

            return false;
        }


        // 1-9. 재검사 진행 여부
        if (Boolean.TRUE.equals(
                question.getRecognitionRetryInProgress())) {

            return false;
        }


        // 1-10. 재검사 횟수 검증
        Integer retryCount =
                question.getRecognitionRetryCount();

        if (retryCount == null
                || retryCount < 0
                || retryCount >= MAX_RETRY_COUNT) {

            return false;
        }


        // 모든 조건 충족
        return true;
    }
}
