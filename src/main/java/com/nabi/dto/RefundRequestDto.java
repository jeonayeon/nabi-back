package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.MembershipHistory;
import com.nabi.entity.RefundRequest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefundRequestDto {
	private Long refundId;
	private Long historyId;
	private String reason;
	private Integer refundAmount;
	private Integer refundPoints;
	private String status;
	private String rejectReason;
	private Long processedBy;
	private String pgRefundId;
	private LocalDateTime requestedAt;
	private LocalDateTime processedAt;
	private String failureCode;
	private String failureMessage;
	private String idempotencyKey;

	public RefundRequest toEntity() {
		return RefundRequest.builder()
				.refundId(refundId)
				.history(historyId == null ? null : MembershipHistory.builder().historyId(historyId).build())
				.reason(reason)
				.refundAmount(refundAmount)
				.refundPoints(refundPoints)
				.status(status)
				.rejectReason(rejectReason)
				.processedBy(processedBy == null ? null : Member.builder().memberId(processedBy).build())
				.pgRefundId(pgRefundId)
				.requestedAt(requestedAt)
				.processedAt(processedAt)
				.failureCode(failureCode)
				.failureMessage(failureMessage)
				.idempotencyKey(idempotencyKey)
				.build();
	}
}
