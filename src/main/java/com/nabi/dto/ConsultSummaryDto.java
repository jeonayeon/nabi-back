package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Consult;
import com.nabi.entity.ConsultSummary;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConsultSummaryDto {
	private Long consultId;
	private String scoreAnalysis;
	private String univVerdict;
	private String seteukDirection;
	private String effortDirection;
	private Integer totalTurn;
	private String baseScore;
	private String targetSnapshot;
	private String recordSnapshot;
	private LocalDateTime createdAt;

	public ConsultSummary toEntity() {
		return ConsultSummary.builder()
				.consultId(consultId)
				.consult(consultId == null ? null : Consult.builder().consultId(consultId).build())
				.scoreAnalysis(scoreAnalysis)
				.univVerdict(univVerdict)
				.seteukDirection(seteukDirection)
				.effortDirection(effortDirection)
				.totalTurn(totalTurn)
				.baseScore(baseScore)
				.targetSnapshot(targetSnapshot)
				.recordSnapshot(recordSnapshot)
				.createdAt(createdAt)
				.build();
	}
}
