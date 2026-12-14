package com.nabi.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nabi.entity.AiCallLog;
import com.nabi.entity.FeaturePolicy;
import com.nabi.entity.Member;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiCallLogDto {
	private Long callId;
	private Long memberId;
	private String aiFnId;
	private String requestId;
	private String provider;
	private String modelName;
	private Integer inputTokens;
	private Integer outputTokens;
	private BigDecimal cost;
	private String currency;
	private String status;
	private Integer durationMs;
	private LocalDateTime createdAt;
	private LocalDateTime finishedAt;
	private String errorType;
	private String errorMessage;
	private Long resolvedBy;
	private LocalDateTime resolvedAt;
	
	// 추가
	private String aiFnName;
	private String memberName;

	public AiCallLog toEntity() {
		return AiCallLog.builder()
				.callId(callId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.aiFn(aiFnId == null ? null : FeaturePolicy.builder().featureCode(aiFnId).build())
				.requestId(requestId)
				.provider(provider)
				.modelName(modelName)
				.inputTokens(inputTokens)
				.outputTokens(outputTokens)
				.cost(cost)
				.currency(currency)
				.status(status)
				.durationMs(durationMs)
				.createdAt(createdAt)
				.finishedAt(finishedAt)
				.errorType(errorType)
				.errorMessage(errorMessage)
				.resolvedBy(resolvedBy == null ? null : Member.builder().memberId(resolvedBy).build())
				.resolvedAt(resolvedAt)
				.build();
	}
}
