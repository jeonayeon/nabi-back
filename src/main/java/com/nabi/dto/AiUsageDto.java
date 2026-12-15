package com.nabi.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;


@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiUsageDto {
	private String featureCode;
	private String name;
	private Long totalCalls;
	private Long failCount;
	private Long inputTokens;
	private Long outputTokens;
	private BigDecimal totalCost;
	
	
}