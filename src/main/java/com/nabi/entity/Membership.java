package com.nabi.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.MembershipDto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "membership")
public class Membership {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "membership_id", nullable = false)
	private Long membershipId;

	@Column(name = "type", length = 10, nullable = false)
	private String type;

	@Column(name = "duration_months", nullable = false)
	private Integer durationMonths;

	@ColumnDefault("0")
	@Column(name = "price", nullable = false)
	private Integer price;

	@Column(name = "features", columnDefinition = "JSON")
	private String features;

	@ColumnDefault("0")
	@Column(name = "monthly_credits", nullable = false)
	private Integer monthlyCredits;

	@ColumnDefault("true")
	@Column(name = "is_use", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean isUse;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (price == null) price = 0;
		if (monthlyCredits == null) monthlyCredits = 0;
		if (isUse == null) isUse = true;
	}

	public MembershipDto toDto() {
		return MembershipDto.builder()
				.membershipId(membershipId)
				.type(type)
				.durationMonths(durationMonths)
				.price(price)
				.features(features)
				.monthlyCredits(monthlyCredits)
				.isUse(isUse)
				.updatedAt(updatedAt)
				.build();
	}
}
