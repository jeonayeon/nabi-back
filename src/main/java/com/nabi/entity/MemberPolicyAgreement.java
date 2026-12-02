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

import com.nabi.dto.MemberPolicyAgreementDto;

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
@Table(name = "member_policy_agreement")
public class MemberPolicyAgreement {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "policy_type", length = 30, nullable = false)
	private String policyType;

	@Column(name = "policy_version", length = 30, nullable = false)
	private String policyVersion;

	@Column(name = "agreed", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean agreed;

	@ColumnDefault("CURRENT_TIMESTAMP")
	@Column(name = "agreed_at", nullable = false)
	private LocalDateTime agreedAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (agreedAt == null) agreedAt = LocalDateTime.now();
	}

	public MemberPolicyAgreementDto toDto() {
		return MemberPolicyAgreementDto.builder()
				.id(id)
				.memberId(member == null ? null : member.getMemberId())
				.policyType(policyType)
				.policyVersion(policyVersion)
				.agreed(agreed)
				.agreedAt(agreedAt)
				.build();
	}
}
