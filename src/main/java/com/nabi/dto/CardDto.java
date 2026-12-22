package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Card;
import com.nabi.entity.Member;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CardDto {
	private Long cardId;
	private Long memberId;
	@com.fasterxml.jackson.annotation.JsonIgnore
	@lombok.ToString.Exclude
	private String billingKeyEncrypted;
	private String cardName;
	private String last;
	private Boolean isDefault;
	private Long defaultMemberId;
	private LocalDateTime createdAt;
	private String status;
	private LocalDateTime deletedAt;

	public Card toEntity() {
		return Card.builder()
				.cardId(cardId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.billingKeyEncrypted(billingKeyEncrypted)
				.cardName(cardName)
				.last(last)
				.isDefault(isDefault)
				.defaultMemberId(defaultMemberId)
				.createdAt(createdAt)
				.status(status)
				.deletedAt(deletedAt)
				.build();
	}
}
