package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.Report;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReportDto {
	private Long reportId;
	private Long memberId;
	private String targetType;
	private Long targetId;
	private String title;
	private String reasons;
	private String detail;
	private String status;
	private String answer;
	private Long answeredBy;
	private LocalDateTime answeredAt;
	private LocalDateTime createdAt;
	
	// 추가
	private String memberName;

	public Report toEntity() {
		return Report.builder()
				.reportId(reportId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.targetType(targetType)
				.targetId(targetId)
				.title(title)
				.reasons(reasons)
				.detail(detail)
				.status(status)
				.answer(answer)
				.answeredBy(answeredBy == null ? null : Member.builder().memberId(answeredBy).build())
				.answeredAt(answeredAt)
				.createdAt(createdAt)
				.build();
	}
}
