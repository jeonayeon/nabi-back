package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Inquiry;
import com.nabi.entity.Member;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InquiryDto {
	private Long inquiryId;
	private Long memberId;
	private String category;
	private String title;
	private String content;
	private String fileName;
	private String status;
	private String answer;
	private Long answeredBy;
	private LocalDateTime answeredAt;
	private LocalDateTime createdAt;
	private String filePath;
	
	// 추가
	private String memberName;

	public Inquiry toEntity() {
		return Inquiry.builder()
				.inquiryId(inquiryId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.category(category)
				.title(title)
				.content(content)
				.fileName(fileName)
				.status(status)
				.answer(answer)
				.answeredBy(answeredBy == null ? null : Member.builder().memberId(answeredBy).build())
				.answeredAt(answeredAt)
				.createdAt(createdAt)
				.filePath(filePath)
				.build();
	}
}
