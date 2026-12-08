package com.nabi.dto.recognition;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiUsageDto {

    private String model;           // 사용 모델

    private Long inputTokens;       // 입력 토큰

    private Long outputTokens;      // 출력 토큰

    private Long totalTokens;       // 전체 토큰

    private Double elapsedSeconds;  // 응답 소요 시간

}