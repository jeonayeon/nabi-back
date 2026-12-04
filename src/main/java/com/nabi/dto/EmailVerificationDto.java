package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.EmailVerification;
import com.nabi.entity.Member;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailVerificationDto {
	private Long verificationId;
//	private Long memberId;
	private String email;
	private String purpose;
	private String codeHash;
	private Integer attemptCount;
	private LocalDateTime expiresAt;
	private LocalDateTime verifiedAt;
	private LocalDateTime usedAt;
	private LocalDateTime createdAt;

	public EmailVerification toEntity() {
		return EmailVerification.builder()
				.verificationId(verificationId)
//				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.email(email)
				.purpose(purpose)
				.codeHash(codeHash)
				.attemptCount(attemptCount)
				.expiresAt(expiresAt)
				.verifiedAt(verifiedAt)
				.usedAt(usedAt)
				.createdAt(createdAt)
				.build();
	}
}
