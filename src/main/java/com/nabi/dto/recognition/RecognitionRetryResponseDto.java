package com.nabi.dto.recognition;

import com.nabi.dto.SubmittedQuestionDto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecognitionRetryResponseDto {

    // 제출 ID
    private Long submissionId;

    // 재검사 대상 문항 ID
    private Long questionId;

    // 재검사 성공 여부
    private Boolean success;

    // 현재 재검사 횟수
    private Integer retryCount;

    // 최대 재검사 횟수
    private Integer maxRetryCount;

    // 남은 재검사 횟수
    private Integer remainingRetryCount;

    // 추가 재검사 가능 여부
    private Boolean canRetry;

    // 사용자 확인 필요 여부
    private Boolean needsReview;

    // 처리 결과 안내
    private String message;

    // 갱신된 문항 정보
    private SubmittedQuestionDto question;

}