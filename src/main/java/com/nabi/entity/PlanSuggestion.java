package com.nabi.entity;

import java.time.LocalDate;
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

import com.nabi.dto.PlanSuggestionDto;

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
@Table(name = "plan_suggestion")
public class PlanSuggestion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "suggest_id", nullable = false)
	private Long suggestId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "s_plan_id", nullable = false)
	private SubjectPlan subjectPlan;

	@Column(name = "origin_type", length = 20, nullable = false)
	private String originType;

	@Column(name = "title", length = 300, nullable = false)
	private String title;

	@Column(name = "reason", columnDefinition = "TEXT")
	private String reason;

	@Column(name = "est_minutes")
	private Integer estMinutes;

	@Column(name = "start_date")
	private LocalDate startDate;

	@Column(name = "end_date")
	private LocalDate endDate;

	@Column(name = "steps", columnDefinition = "JSON")
	private String steps;

	@ColumnDefault("'OFFERED'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (status == null) status = "OFFERED";
	}

	public PlanSuggestionDto toDto() {
		return PlanSuggestionDto.builder()
				.suggestId(suggestId)
				.subjectPlanId(subjectPlan == null ? null : subjectPlan.getSubjectPlanId())
				.originType(originType)
				.title(title)
				.reason(reason)
				.estMinutes(estMinutes)
				.startDate(startDate)
				.endDate(endDate)
				.steps(steps)
				.status(status)
				.createdAt(createdAt)
				.build();
	}
}
