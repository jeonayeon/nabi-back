
package com.nabi.dto.grading;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiRetryGradingResponseDto {

    // ========================================
    // 1. 채점 성공 여부
    // ========================================
    private Boolean success;

    // ========================================
    // 2. 대상 식별 정보
    // ========================================
    private Long wrongNoteId;

    private Long questionId;

    // ========================================
    // 3. AI 재채점 결과
    // ========================================
    private AiRetryGradingResultDto result;

    // ========================================
    // 4. AI 토큰 사용량
    // ========================================
    private AiGradingUsageDto usage;

    // ========================================
    // 5. 처리 결과 메시지
    // ========================================
    private String message;

}
