package com.nabi.entity;

import java.math.BigDecimal;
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
import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.PlanDto;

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
@Table(name = "plan")
public class Plan {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "plan_id", nullable = false)
	private Long planId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "plan_type", length = 10, nullable = false)
	private String planType;

	@Column(name = "name", length = 200, nullable = false)
	private String name;

	@ColumnDefault("'ACTIVE'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@Column(name = "start_date", nullable = false)
	private LocalDate startDate;

	@Column(name = "end_date", nullable = false)
	private LocalDate endDate;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "end_exam_id")
	private ExamSchedule endExam;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "roadmap_id")
	private Roadmap roadmap;

	@Column(name = "canceled_day")
	private LocalDate canceledDay;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	@ColumnDefault("0")
	@Column(name = "mon_minutes", nullable = false)
	private Integer monMinutes;

	@ColumnDefault("0")
	@Column(name = "tue_minutes", nullable = false)
	private Integer tueMinutes;

	@ColumnDefault("0")
	@Column(name = "wed_minutes", nullable = false)
	private Integer wedMinutes;

	@ColumnDefault("0")
	@Column(name = "thu_minutes", nullable = false)
	private Integer thuMinutes;

	@ColumnDefault("0")
	@Column(name = "fri_minutes", nullable = false)
	private Integer friMinutes;

	@ColumnDefault("0")
	@Column(name = "sat_minutes", nullable = false)
	private Integer satMinutes;

	@ColumnDefault("0")
	@Column(name = "sun_minutes", nullable = false)
	private Integer sunMinutes;

	@Column(name = "grade_target", precision = 4, scale = 2)
	private BigDecimal gradeTarget;

	@Column(name = "ratio_pct", columnDefinition = "JSON")
	private String ratioPct;

	@Column(name = "ai_ratio_pct", columnDefinition = "JSON")
	private String aiRatioPct;

	@Column(name = "ai_summary", columnDefinition = "TEXT")
	private String aiSummary;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "kor_s_plan_id")
	private SubjectPlan korSubjectPlan;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "math_s_plan_id")
	private SubjectPlan mathSubjectPlan;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "eng_s_plan_id")
	private SubjectPlan engSubjectPlan;

	@Column(name = "completed_at")
	private LocalDateTime completedAt;

	@Column(name = "excluded_dates", columnDefinition = "JSON")
	private String excludedDates;

	// 1단계 "반영할 내 데이터" 체크 상태. 반영/미반영 true/false만 저장 (예: {"roadmap":true,"jokbo":false})
	@Column(name = "applied_data", columnDefinition = "JSON")
	private String appliedData;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (status == null) status = "ACTIVE";
		if (monMinutes == null) monMinutes = 0;
		if (tueMinutes == null) tueMinutes = 0;
		if (wedMinutes == null) wedMinutes = 0;
		if (thuMinutes == null) thuMinutes = 0;
		if (friMinutes == null) friMinutes = 0;
		if (satMinutes == null) satMinutes = 0;
		if (sunMinutes == null) sunMinutes = 0;
	}

	public PlanDto toDto() {
		return PlanDto.builder()
				.planId(planId)
				.memberId(member == null ? null : member.getMemberId())
				.planType(planType)
				.name(name)
				.status(status)
				.startDate(startDate)
				.endDate(endDate)
				.endExamId(endExam == null ? null : endExam.getScheduleId())
				.roadmapId(roadmap == null ? null : roadmap.getRoadmapId())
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
				.korSubjectPlanId(korSubjectPlan == null ? null : korSubjectPlan.getSubjectPlanId())
				.mathSubjectPlanId(mathSubjectPlan == null ? null : mathSubjectPlan.getSubjectPlanId())
				.engSubjectPlanId(engSubjectPlan == null ? null : engSubjectPlan.getSubjectPlanId())
				.completedAt(completedAt)
				.excludedDates(excludedDates)
				.appliedData(appliedData)
				.build();
	}
}
