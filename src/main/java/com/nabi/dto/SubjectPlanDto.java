package com.nabi.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nabi.entity.Subject;
import com.nabi.entity.SubjectPlan;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SubjectPlanDto {
	private Long subjectPlanId;
	private String subjectCode;
	private BigDecimal targetGrade;
	private String goal;
	private String learningStrategy;
	private String milestones;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;

	public SubjectPlan toEntity() {
		return SubjectPlan.builder()
				.subjectPlanId(subjectPlanId)
				.subjectCode(subjectCode == null ? null : Subject.builder().subjectCode(subjectCode).build())
				.targetGrade(targetGrade)
				.goal(goal)
				.learningStrategy(learningStrategy)
				.milestones(milestones)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}
