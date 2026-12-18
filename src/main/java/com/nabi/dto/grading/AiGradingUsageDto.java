package com.nabi.dto.grading;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiGradingUsageDto {

	// 사용 AI 모델
    private String model;

    // 입력 토큰 사용량
    private Long inputTokens;

    // 출력 토큰 사용량
    private Long outputTokens;

}