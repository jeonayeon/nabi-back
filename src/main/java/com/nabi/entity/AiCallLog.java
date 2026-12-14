package com.nabi.entity;

import java.math.BigDecimal;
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

import com.nabi.dto.AiCallLogDto;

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
@Table(name = "ai_call_log")
public class AiCallLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "call_id", nullable = false)
	private Long callId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id")
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "ai_fn_id", nullable = false)
	private FeaturePolicy aiFn;

	@Column(name = "request_id", length = 100, nullable = false)
	private String requestId;

	@Column(name = "provider", length = 30, nullable = false)
	private String provider;

	@Column(name = "model_name", length = 100, nullable = false)
	private String modelName;

	@Column(name = "input_tokens")
	private Integer inputTokens;

	@Column(name = "output_tokens")
	private Integer outputTokens;

	@Column(name = "cost", precision = 16, scale = 8)
	private BigDecimal cost;

	@Column(name = "currency", columnDefinition = "CHAR(3)")
	private String currency;

	@ColumnDefault("'PENDING'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@Column(name = "duration_ms")
	private Integer durationMs;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "finished_at")
	private LocalDateTime finishedAt;

	@Column(name = "error_type", length = 50)
	private String errorType;

	@Column(name = "error_message", columnDefinition = "TEXT")
	private String errorMessage;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "resolved_by")
	private Member resolvedBy;

	@Column(name = "resolved_at")
	private LocalDateTime resolvedAt;
	
	@Column(name = "admin_memo")
	private String adminMemo;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (status == null) status = "PENDING";
	}

	public AiCallLogDto toDto() {
		return AiCallLogDto.builder()
				.callId(callId)
				.memberId(member == null ? null : member.getMemberId())
				.aiFnId(aiFn == null ? null : aiFn.getFeatureCode())
				.requestId(requestId)
				.provider(provider)
				.modelName(modelName)
				.inputTokens(inputTokens)
				.outputTokens(outputTokens)
				.cost(cost)
				.currency(currency)
				.status(status)
				.durationMs(durationMs)
				.createdAt(createdAt)
				.finishedAt(finishedAt)
				.errorType(errorType)
				.errorMessage(errorMessage)
				.resolvedBy(resolvedBy == null ? null : resolvedBy.getMemberId())
				.resolvedAt(resolvedAt)
				.aiFnName(aiFn == null ? null : aiFn.getName())
				.memberName(member == null ? null : member.getName())
				.build();
	}
}
