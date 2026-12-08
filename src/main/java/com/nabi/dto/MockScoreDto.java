package com.nabi.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.MockScore;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MockScoreDto {
	private Long mockId;
	private Long memberId;
	private Integer schoolGrade;
	private String examKind;
	private String examName;
	private LocalDate examDate;
	private String examOrg;
	private BigDecimal avgGrade;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;

	public MockScore toEntity() {
		return MockScore.builder()
				.mockId(mockId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.schoolGrade(schoolGrade)
				.examKind(examKind)
				.examName(examName)
				.examDate(examDate)
				.examOrg(examOrg)
				.avgGrade(avgGrade)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}