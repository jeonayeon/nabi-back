package com.nabi.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.FeaturePolicyDto;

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
@Entity
@Table(name = "feature_policy")
public class FeaturePolicy {

	@Id
	@Column(name = "feature_code", length = 50, nullable = false)
	private String featureCode;

	@Column(name = "name", length = 100, nullable = false)
	private String name;

	@ColumnDefault("true")
	@Column(name = "free_enabled", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean freeEnabled;

	@ColumnDefault("true")
	@Column(name = "premium_enabled", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean premiumEnabled;

	@ColumnDefault("true")
	@Column(name = "is_enabled", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean isEnabled;

	@Column(name = "free_limit")
	private Integer freeLimit;

	@Column(name = "premium_limit")
	private Integer premiumLimit;

	@Column(name = "unit", length = 20)
	private String unit;

	@Column(name = "limit_period", length = 20)
	private String limitPeriod;

	@Column(name = "credit_cost")
	private Integer creditCost;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "updated_by")
	private Member updatedBy;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (freeEnabled == null) freeEnabled = true;
		if (premiumEnabled == null) premiumEnabled = true;
		if (isEnabled == null) isEnabled = true;
	}

	public FeaturePolicyDto toDto() {
		return FeaturePolicyDto.builder()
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
				.updatedBy(updatedBy == null ? null : updatedBy.getMemberId())
				.updatedAt(updatedAt)
				.build();
	}
}
