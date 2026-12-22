package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Card;
import com.nabi.entity.Member;
import com.nabi.entity.Membership;
import com.nabi.entity.MembershipUser;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MembershipUserDto {
	private Long membershipUserId;
	private Long memberId;
	private Long membershipId;
	private Long cardId;
	private LocalDateTime startAt;
	private LocalDateTime endAt;
	private LocalDateTime nextPayAt;
	private String status;
	private Boolean autoPayment;
	private Boolean autoPoint;
	private String cancelReason;
	private LocalDateTime cancelAt;
	private Long nextMembershipId;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;
	
	// 추가
	private String memberName;
	private Integer membershipPrice;
	private String membershipType;
	private Boolean tossTest;

	public MembershipUser toEntity() {
		return MembershipUser.builder()
				.membershipUserId(membershipUserId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.membership(membershipId == null ? null : Membership.builder().membershipId(membershipId).build())
				.card(cardId == null ? null : Card.builder().cardId(cardId).build())
				.startAt(startAt)
				.endAt(endAt)
				.nextPayAt(nextPayAt)
				.status(status)
				.autoPayment(autoPayment)
				.autoPoint(autoPoint)
				.cancelReason(cancelReason)
				.cancelAt(cancelAt)
				.nextMembership(nextMembershipId == null ? null : Membership.builder().membershipId(nextMembershipId).build())
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}
