package com.nabi.dto;

import java.time.LocalDateTime;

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
public class FeaturePolicyDto {
	private String featureCode;
	private String name;
	private Boolean freeEnabled;
	private Boolean premiumEnabled;
	private Boolean isEnabled;
	private Integer freeLimit;
	private Integer premiumLimit;
	private String unit;
	private String limitPeriod;
	private Integer creditCost;
	private Long updatedBy;
	private LocalDateTime updatedAt;

	public FeaturePolicy toEntity() {
		return FeaturePolicy.builder()
				.featureCode(featureCode)
				.name(name)
				.freeEnabled(freeEnabled)
				.premiumEnabled(premiumEnabled)
				.isEnabled(isEnabled)
				.freeLimit(freeLimit)
				.premiumLimit(premiumLimit)
				.unit(unit)
				.limitPeriod(limitPeriod)
				.creditCost(creditCost)
				.updatedBy(updatedBy == null ? null : Member.builder().memberId(updatedBy).build())
				.updatedAt(updatedAt)
				.build();
	}
}
