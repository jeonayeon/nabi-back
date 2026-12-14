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
import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.MembershipUserDto;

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
@Table(name = "membership_user")
public class MembershipUser {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "membership_user_id", nullable = false)
	private Long membershipUserId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "membership_id", nullable = false)
	private Membership membership;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "card_id")
	private Card card;

	@Column(name = "start_at")
	private LocalDateTime startAt;

	@Column(name = "end_at")
	private LocalDateTime endAt;

	@Column(name = "next_pay_at")
	private LocalDateTime nextPayAt;

	@ColumnDefault("'SUCCESS'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@ColumnDefault("false")
	@Column(name = "auto_payment", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean autoPayment;

	@ColumnDefault("false")
	@Column(name = "auto_point", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean autoPoint;

	@Column(name = "cancel_reason", columnDefinition = "TEXT")
	private String cancelReason;

	@Column(name = "cancel_at")
	private LocalDateTime cancelAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "next_membership_id")
	private Membership nextMembership;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (status == null) status = "FREE";
		if (autoPayment == null) autoPayment = false;
		if (autoPoint == null) autoPoint = false;
	}

	public MembershipUserDto toDto() {
		return MembershipUserDto.builder()
				.membershipUserId(membershipUserId)
				.memberId(member == null ? null : member.getMemberId())
				.membershipId(membership == null ? null : membership.getMembershipId())
				.cardId(card == null ? null : card.getCardId())
				.startAt(startAt)
				.endAt(endAt)
				.nextPayAt(nextPayAt)
				.status(status)
				.autoPayment(autoPayment)
				.autoPoint(autoPoint)
				.cancelReason(cancelReason)
				.cancelAt(cancelAt)
				.nextMembershipId(nextMembership == null ? null : nextMembership.getMembershipId())
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.memberName(member == null ? null : member.getName())
				.membershipPrice(membership == null ? null : membership.getPrice())
				.build();
	}
}
