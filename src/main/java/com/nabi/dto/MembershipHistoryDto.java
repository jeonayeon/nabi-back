package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Card;
import com.nabi.entity.Member;
import com.nabi.entity.Membership;
import com.nabi.entity.MembershipHistory;
import com.nabi.entity.MembershipUser;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MembershipHistoryDto {
	private Long historyId;
	private Long memberId;
	private Long membershipUserId;
	private Long membershipId;
	private String type;
	private String orderNo;
	private Integer amount;
	private Integer usePoint;
	private String payType;
	private String status;
	private String pgTid;
	private String receiptUrl;
	private LocalDateTime periodStart;
	private LocalDateTime periodEnd;
	private LocalDateTime paidAt;
	private LocalDateTime createdAt;
	private String failureCode;
	private String failureMessage;
	private Long cardId;
	private String idempotencyKey;

	public MembershipHistory toEntity() {
		return MembershipHistory.builder()
				.historyId(historyId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.membershipUser(membershipUserId == null ? null : MembershipUser.builder().membershipUserId(membershipUserId).build())
				.membership(membershipId == null ? null : Membership.builder().membershipId(membershipId).build())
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
				.card(cardId == null ? null : Card.builder().cardId(cardId).build())
				.idempotencyKey(idempotencyKey)
				.build();
	}
}
