package com.nabi.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;

import com.nabi.dto.ConsultSummaryDto;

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
@Table(name = "consult_summary")
public class ConsultSummary {

	@Id
	@Column(name = "consult_id", nullable = false)
	private Long consultId;

	// PK 가 곧 FK 인 1:1 관계. FK 제약 생성과 save() 를 위해 ManyToOne 으로 매핑
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "consult_id", insertable = false, updatable = false)
	private Consult consult;

	@Column(name = "score_analysis", columnDefinition = "JSON")
	private String scoreAnalysis;

	@Column(name = "univ_verdict", columnDefinition = "JSON")
	private String univVerdict;

	@Column(name = "seteuk_direction", columnDefinition = "JSON")
	private String seteukDirection;

	@Column(name = "effort_direction", columnDefinition = "JSON")
	private String effortDirection;

	@Column(name = "total_turn", nullable = false)
	private Integer totalTurn;

	@Column(name = "base_score", nullable = false, columnDefinition = "JSON")
	private String baseScore;

	@Column(name = "target_snapshot", columnDefinition = "JSON")
	private String targetSnapshot;

	@Column(name = "record_snapshot", columnDefinition = "JSON")
	private String recordSnapshot;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	public ConsultSummaryDto toDto() {
		return ConsultSummaryDto.builder()
				.consultId(consultId)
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
