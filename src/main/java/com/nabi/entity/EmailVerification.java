package com.nabi.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import com.nabi.dto.EmailVerificationDto;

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
@Table(name = "email_verification")
public class EmailVerification {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "verification_id", nullable = false)
	private Long verificationId;

//	@ManyToOne(fetch = FetchType.LAZY)
//	@JoinColumn(name = "member_id")
//	private Member member;

	@Column(name = "email", length = 254, nullable = false)
	private String email;

	@Column(name = "purpose", length = 30, nullable = false)
	private String purpose;

	@Column(name = "code_hash", length = 255, nullable = false)
	private String codeHash;

	@ColumnDefault("0")
	@Column(name = "attempt_count", nullable = false)
	private Integer attemptCount;

	@Column(name = "expires_at", nullable = false)
	private LocalDateTime expiresAt;

	@Column(name = "verified_at")
	private LocalDateTime verifiedAt;

	@Column(name = "used_at")
	private LocalDateTime usedAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (attemptCount == null) attemptCount = 0;
	}

	public EmailVerificationDto toDto() {
		return EmailVerificationDto.builder()
				.verificationId(verificationId)
//				.memberId(member == null ? null : member.getMemberId())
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
