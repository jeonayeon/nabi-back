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

import com.nabi.dto.MembershipHistoryDto;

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
@Table(name = "membership_history")
public class MembershipHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "history_id", nullable = false)
	private Long historyId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "membership_user_id", nullable = false)
	private MembershipUser membershipUser;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "membership_id", nullable = false)
	private Membership membership;

	@Column(name = "type", length = 10, nullable = false)
	private String type;

	@Column(name = "order_no", length = 100, nullable = false)
	private String orderNo;

	@Column(name = "amount", nullable = false)
	private Integer amount;

	@ColumnDefault("0")
	@Column(name = "use_point", nullable = false)
	private Integer usePoint;

	@Column(name = "pay_type", length = 20, nullable = false)
	private String payType;

	@ColumnDefault("'PENDING'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@Column(name = "pg_tid", length = 200)
	private String pgTid;

	@Column(name = "receipt_url", length = 500)
	private String receiptUrl;

	@Column(name = "period_start")
	private LocalDateTime periodStart;

	@Column(name = "period_end")
	private LocalDateTime periodEnd;

	@Column(name = "paid_at")
	private LocalDateTime paidAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "failure_code", length = 100)
	private String failureCode;

	@Column(name = "failure_message", length = 500)
	private String failureMessage;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "card_id")
	private Card card;

	@Column(name = "idempotency_key", length = 36, unique = true)
	private String idempotencyKey;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (usePoint == null) usePoint = 0;
		if (status == null) status = "PENDING";
	}

	public MembershipHistoryDto toDto() {
		return MembershipHistoryDto.builder()
				.historyId(historyId)
				.memberId(member == null ? null : member.getMemberId())
				.membershipUserId(membershipUser == null ? null : membershipUser.getMembershipUserId())
				.membershipId(membership == null ? null : membership.getMembershipId())
				.type(type)
				.orderNo(orderNo)
				.amount(amount)
				.usePoint(usePoint)
				.payType(payType)
				.status(status)
				.pgTid(pgTid)
				.receiptUrl(receiptUrl)
				.periodStart(periodStart)
				.periodEnd(periodEnd)
				.paidAt(paidAt)
				.createdAt(createdAt)
				.failureCode(failureCode)
				.failureMessage(failureMessage)
				.cardId(card == null ? null : card.getCardId())
				.idempotencyKey(idempotencyKey)
				.build();
	}
}
