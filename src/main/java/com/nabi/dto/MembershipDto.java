package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Membership;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MembershipDto {
	private Long membershipId;
	private String type;
	private Integer durationMonths;
	private Integer price;
	private String features;
	private Integer monthlyCredits;
	private Boolean isUse;
	private LocalDateTime updatedAt;
	


	public Membership toEntity() {
		return Membership.builder()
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
