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

import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.CreditBalanceDto;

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
@Table(name = "credit_balance")
public class CreditBalance {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "credit_balance_id", nullable = false)
	private Long creditBalanceId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "period_start", nullable = false)
	private LocalDateTime periodStart;

	@Column(name = "period_end", nullable = false)
	private LocalDateTime periodEnd;

	@Column(name = "granted", nullable = false)
	private Integer granted;

	@Column(name = "balance", nullable = false)
	private Integer balance;

	@Column(name = "free_wallet")
	private Boolean freeWallet;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	public CreditBalanceDto toDto() {
		return CreditBalanceDto.builder()
				.creditBalanceId(creditBalanceId)
				.memberId(member == null ? null : member.getMemberId())
				.periodStart(periodStart)
				.periodEnd(periodEnd)
				.granted(granted)
				.balance(balance)
				.updatedAt(updatedAt)
				.build();
	}
}
