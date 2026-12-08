package com.nabi.dto.grading;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GradingResponseDto {

    // 문제 제출 ID
    private Long submissionId;

    // 채점 시도 ID
    private Long attemptId;

    // 요청 처리 성공 여부
    private Boolean success;

    // 채점 상태
    private String status;

    // 신규 채점 시도 여부
    private Boolean newAttempt;

    // 채점 완료 여부
    private Boolean completed;

    // 채점 결과 조회 가능 여부
    private Boolean canViewResult;

    // 새로운 채점 요청 가능 여부
    private Boolean canRetry;

    // 처리 결과 메시지
    private String message;

}