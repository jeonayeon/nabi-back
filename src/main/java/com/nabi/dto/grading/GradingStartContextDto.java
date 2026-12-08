package com.nabi.dto.grading;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GradingStartContextDto {

    // 회원 ID
    private Long memberId;

    // 제출 ID
    private Long submissionId;

    // 채점 시도 ID
    private Long attemptId;

    // 채점 요청 식별값
    private String requestKey;

    // 채점 상태
    private String status;

    // 신규 채점 요청 여부
    private Boolean newAttempt;

    // AI 호출 필요 여부
    private Boolean callRequired;

    // Python AI 채점 요청 데이터
    private AiGradingRequestDto aiRequest;

    // 처리 결과 메시지
    private String message;

}