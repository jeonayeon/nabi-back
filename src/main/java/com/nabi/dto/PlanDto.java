package com.nabi.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.nabi.entity.ExamSchedule;
import com.nabi.entity.Member;
import com.nabi.entity.Plan;
import com.nabi.entity.Roadmap;
import com.nabi.entity.SubjectPlan;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlanDto {
	private Long planId;
	private Long memberId;
	private String planType;
	private String name;
	private String status;
	private LocalDate startDate;
	private LocalDate endDate;
	private Long endExamId;
	private Long roadmapId;
	private LocalDate canceledDay;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;
	private Integer monMinutes;
	private Integer tueMinutes;
	private Integer wedMinutes;
	private Integer thuMinutes;
	private Integer friMinutes;
	private Integer satMinutes;
	private Integer sunMinutes;
	private BigDecimal gradeTarget;
	private String ratioPct;
	private String aiRatioPct;
	private String aiSummary;
	private Long korSubjectPlanId;
	private Long mathSubjectPlanId;
	private Long engSubjectPlanId;
	private LocalDateTime completedAt;
	private String excludedDates;
	private String appliedData;
	


	public Plan toEntity() {
		return Plan.builder()
				.planId(planId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.planType(planType)
				.name(name)
				.status(status)
				.startDate(startDate)
				.endDate(endDate)
				.endExam(endExamId == null ? null : ExamSchedule.builder().scheduleId(endExamId).build())
				.roadmap(roadmapId == null ? null : Roadmap.builder().roadmapId(roadmapId).build())
				.canceledDay(canceledDay)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.monMinutes(monMinutes)
				.tueMinutes(tueMinutes)
				.wedMinutes(wedMinutes)
				.thuMinutes(thuMinutes)
				.friMinutes(friMinutes)
				.satMinutes(satMinutes)
				.sunMinutes(sunMinutes)
				.gradeTarget(gradeTarget)
				.ratioPct(ratioPct)
				.aiRatioPct(aiRatioPct)
				.aiSummary(aiSummary)
				.korSubjectPlan(korSubjectPlanId == null ? null : SubjectPlan.builder().subjectPlanId(korSubjectPlanId).build())
				.mathSubjectPlan(mathSubjectPlanId == null ? null : SubjectPlan.builder().subjectPlanId(mathSubjectPlanId).build())
				.engSubjectPlan(engSubjectPlanId == null ? null : SubjectPlan.builder().subjectPlanId(engSubjectPlanId).build())
				.completedAt(completedAt)
				.excludedDates(excludedDates)
				.appliedData(appliedData)
				.build();
	}
}
