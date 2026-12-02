package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.PointHistory;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PointHistoryDto {
	private Long pointId;
	private Long memberId;
	private String type;
	private Long amount;
	private Long balance;
	private String content;
	private String refType;
	private Long refId;
	private String eventKey;
	private Long processedBy;
	private LocalDateTime createdAt;

	public PointHistory toEntity() {
		return PointHistory.builder()
				.pointId(pointId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.type(type)
				.amount(amount)
				.balance(balance)
				.content(content)
				.refType(refType)
				.refId(refId)
				.eventKey(eventKey)
				.processedBy(processedBy == null ? null : Member.builder().memberId(processedBy).build())
				.createdAt(createdAt)
				.build();
	}
}
