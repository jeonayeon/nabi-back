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

import com.nabi.dto.RefundRequestDto;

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
@Table(name = "refund_request")
public class RefundRequest {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "refund_id", nullable = false)
	private Long refundId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "history_id", nullable = false)
	private MembershipHistory history;

	@Column(name = "reason", nullable = false, columnDefinition = "TEXT")
	private String reason;

	@Column(name = "refund_amount", nullable = false)
	private Integer refundAmount;

	@ColumnDefault("0")
	@Column(name = "refund_points", nullable = false)
	private Integer refundPoints;

	@ColumnDefault("'PENDING'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@Column(name = "reject_reason", columnDefinition = "TEXT")
	private String rejectReason;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "processed_by")
	private Member processedBy;

	@Column(name = "pg_refund_id", length = 200)
	private String pgRefundId;

	@ColumnDefault("CURRENT_TIMESTAMP")
	@Column(name = "requested_at", nullable = false)
	private LocalDateTime requestedAt;

	@Column(name = "processed_at")
	private LocalDateTime processedAt;

	@Column(name = "failure_code", length = 100)
	private String failureCode;

	@Column(name = "failure_message", length = 500)
	private String failureMessage;

	@Column(name = "idempotency_key", length = 36, unique = true)
	private String idempotencyKey;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (refundPoints == null) refundPoints = 0;
		if (status == null) status = "PENDING";
		if (requestedAt == null) requestedAt = LocalDateTime.now();
	}

	public RefundRequestDto toDto() {
		return RefundRequestDto.builder()
				.refundId(refundId)
				.historyId(history == null ? null : history.getHistoryId())
				.reason(reason)
				.refundAmount(refundAmount)
				.refundPoints(refundPoints)
				.status(status)
				.rejectReason(rejectReason)
				.processedBy(processedBy == null ? null : processedBy.getMemberId())
				.pgRefundId(pgRefundId)
				.requestedAt(requestedAt)
				.processedAt(processedAt)
				.failureCode(failureCode)
				.failureMessage(failureMessage)
				.idempotencyKey(idempotencyKey)
				.build();
	}
}
