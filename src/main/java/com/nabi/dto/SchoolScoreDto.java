package com.nabi.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.SchoolScore;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SchoolScoreDto {
	private Long scoreId;
	private Long memberId;
	private String schoolLevel;
	private Integer schoolGrade;
	private Integer semester;
	private BigDecimal avgGrade;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;

	public SchoolScore toEntity() {
		return SchoolScore.builder()
				.scoreId(scoreId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.schoolLevel(schoolLevel)
				.schoolGrade(schoolGrade)
				.semester(semester)
				.avgGrade(avgGrade)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}
