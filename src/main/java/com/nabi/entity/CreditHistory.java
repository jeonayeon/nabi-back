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
import javax.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;

import com.nabi.dto.CreditHistoryDto;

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
@Table(name = "credit_history")
public class CreditHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "credit_id", nullable = false)
	private Long creditId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "credit_balance_id", nullable = false)
	private CreditBalance creditBalance;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "call_id")
	private AiCallLog call;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "ai_fn_id")
	private FeaturePolicy aiFn;

	@Column(name = "type", length = 20, nullable = false)
	private String type;

	@Column(name = "amount", nullable = false)
	private Integer amount;

	@Column(name = "balance", nullable = false)
	private Integer balance;

	@Column(name = "event_key", length = 150, nullable = false)
	private String eventKey;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	public CreditHistoryDto toDto() {
		return CreditHistoryDto.builder()
				.creditId(creditId)
				.creditBalanceId(creditBalance == null ? null : creditBalance.getCreditBalanceId())
				.callId(call == null ? null : call.getCallId())
				.aiFnId(aiFn == null ? null : aiFn.getFeatureCode())
				.type(type)
				.amount(amount)
				.balance(balance)
				.eventKey(eventKey)
				.createdAt(createdAt)
				.build();
	}
}
