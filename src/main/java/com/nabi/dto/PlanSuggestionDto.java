package com.nabi.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.nabi.entity.PlanSuggestion;
import com.nabi.entity.SubjectPlan;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlanSuggestionDto {
	private Long suggestId;
	private Long subjectPlanId;
	private String originType;
	// 추가
	private Long levelTestSessionId;
	private Integer levelTestRecommendationNo;
	private String title;
	private String reason;
	private Integer estMinutes;
	private LocalDate startDate;
	private LocalDate endDate;
	private String steps;
	private String status;
	private LocalDateTime createdAt;
	private String concept;
	private LocalDateTime conceptCreatedAt;

	public PlanSuggestion toEntity() {
		return PlanSuggestion.builder()
				.suggestId(suggestId)
				.subjectPlan(subjectPlanId == null ? null : SubjectPlan.builder().subjectPlanId(subjectPlanId).build())
				.originType(originType)
				.levelTestSessionId(levelTestSessionId)
				.levelTestRecommendationNo(levelTestRecommendationNo)
				.title(title)
				.reason(reason)
				.estMinutes(estMinutes)
				.startDate(startDate)
				.endDate(endDate)
				.steps(steps)
				.status(status)
				.createdAt(createdAt)
				.concept(concept)
				.conceptCreatedAt(conceptCreatedAt)
				.build();
	}
}
