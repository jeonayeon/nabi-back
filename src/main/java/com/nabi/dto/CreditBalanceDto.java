package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.CreditBalance;
import com.nabi.entity.Member;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreditBalanceDto {
	private Long creditBalanceId;
	private Long memberId;
	private LocalDateTime periodStart;
	private LocalDateTime periodEnd;
	private Integer granted;
	private Integer balance;
	private LocalDateTime updatedAt;

	public CreditBalance toEntity() {
		return CreditBalance.builder()
				.creditBalanceId(creditBalanceId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.periodStart(periodStart)
				.periodEnd(periodEnd)
				.granted(granted)
				.balance(balance)
				.updatedAt(updatedAt)
				.build();
	}
}
