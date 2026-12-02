package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.MemberPolicyAgreement;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MemberPolicyAgreementDto {
	private Long id;
	private Long memberId;
	private String policyType;
	private String policyVersion;
	private Boolean agreed;
	private LocalDateTime agreedAt;

	public MemberPolicyAgreement toEntity() {
		return MemberPolicyAgreement.builder()
				.id(id)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.policyType(policyType)
				.policyVersion(policyVersion)
				.agreed(agreed)
				.agreedAt(agreedAt)
				.build();
	}
}
