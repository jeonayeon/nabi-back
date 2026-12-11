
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
public class AiRetryGradingResultDto {

    // ========================================
    // 1. 채점 처리 상태
    // ========================================
    private String status;

    // ========================================
    // 2. 정오답 여부
    // ========================================
    private Boolean isCorrect;

    // ========================================
    // 3. 재풀이 채점 피드백
    // ========================================
    private String feedback;

    // ========================================
    // 4. 채점 불가 및 실패 사유
    // ========================================
    private String failureReason;

}
