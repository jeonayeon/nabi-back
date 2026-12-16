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
import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.StudyDto;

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
@Table(name = "study")
public class Study {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "study_id", nullable = false)
	private Long studyId;

	@Column(name = "study_group_id", nullable = false)
	private Long studyGroupId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "plan_id", nullable = false)
	private Plan plan;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "s_plan_id", nullable = false)
	private SubjectPlan subjectPlan;

	@Column(name = "category", length = 30)
	private String category;

	@Column(name = "title", length = 300, nullable = false)
	private String title;

	@Column(name = "study_date", nullable = false)
	private LocalDate studyDate;

	@Column(name = "est_minutes", nullable = false)
	private Integer estMinutes;

	@ColumnDefault("true")
	@Column(name = "is_active", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean isActive;

	@Column(name = "reason", columnDefinition = "TEXT")
	private String reason;

	@Column(name = "reason_tags", columnDefinition = "JSON")
	private String reasonTags;

	@Column(name = "steps", columnDefinition = "JSON")
	private String steps;

	@Column(name = "memo", columnDefinition = "TEXT")
	private String memo;

	@ColumnDefault("false")
	@Column(name = "checked", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean checked;

	// 문제풀이(풀이를 올려 채점)가 있는 할 일인지. AI 제안(SUGGEST)은 앱 안에서 풀어서 false다
	@ColumnDefault("false")
	@Column(name = "has_problem", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean hasProblem;

	@Column(name = "checked_at")
	private LocalDateTime checkedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "source_suggest_id")
	private PlanSuggestion sourceSuggest;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (isActive == null) isActive = true;
		if (checked == null) checked = false;
		if (hasProblem == null) hasProblem = false;
	}

	public StudyDto toDto() {
		return StudyDto.builder()
				.studyId(studyId)
				.studyGroupId(studyGroupId)
				.planId(plan == null ? null : plan.getPlanId())
				.subjectPlanId(subjectPlan == null ? null : subjectPlan.getSubjectPlanId())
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
				.sourceSuggestId(sourceSuggest == null ? null : sourceSuggest.getSuggestId())
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}
