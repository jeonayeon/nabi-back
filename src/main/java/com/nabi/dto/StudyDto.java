package com.nabi.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.nabi.entity.Plan;
import com.nabi.entity.PlanSuggestion;
import com.nabi.entity.Study;
import com.nabi.entity.SubjectPlan;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudyDto {
	private Long studyId;
	private Long studyGroupId;
	private Long planId;
	private Long subjectPlanId;
	private String category;
	private String title;
	private LocalDate studyDate;
	private Integer estMinutes;
	private Boolean isActive;
	private String reason;
	private String reasonTags;
	private String steps;
	private String memo;
	private Boolean checked;
	private Boolean hasProblem;
	private LocalDateTime checkedAt;
	private Long sourceSuggestId;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;

	public Study toEntity() {
		return Study.builder()
				.studyId(studyId)
				.studyGroupId(studyGroupId)
				.plan(planId == null ? null : Plan.builder().planId(planId).build())
				.subjectPlan(subjectPlanId == null ? null : SubjectPlan.builder().subjectPlanId(subjectPlanId).build())
				.category(category)
				.title(title)
				.studyDate(studyDate)
				.estMinutes(estMinutes)
				.isActive(isActive)
				.reason(reason)
				.reasonTags(reasonTags)
				.steps(steps)
				.memo(memo)
				.checked(checked)
				.hasProblem(hasProblem)
				.checkedAt(checkedAt)
				.sourceSuggest(sourceSuggestId == null ? null : PlanSuggestion.builder().suggestId(sourceSuggestId).build())
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}
