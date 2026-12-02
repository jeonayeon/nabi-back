package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.AiCallLog;
import com.nabi.entity.CreditBalance;
import com.nabi.entity.CreditHistory;
import com.nabi.entity.FeaturePolicy;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreditHistoryDto {
	private Long creditId;
	private Long creditBalanceId;
	private Long callId;
	private String aiFnId;
	private String type;
	private Integer amount;
	private Integer balance;
	private String eventKey;
	private LocalDateTime createdAt;

	public CreditHistory toEntity() {
		return CreditHistory.builder()
				.creditId(creditId)
				.creditBalance(creditBalanceId == null ? null : CreditBalance.builder().creditBalanceId(creditBalanceId).build())
				.call(callId == null ? null : AiCallLog.builder().callId(callId).build())
				.aiFn(aiFnId == null ? null : FeaturePolicy.builder().featureCode(aiFnId).build())
				.type(type)
				.amount(amount)
				.balance(balance)
				.eventKey(eventKey)
				.createdAt(createdAt)
				.build();
	}
}
