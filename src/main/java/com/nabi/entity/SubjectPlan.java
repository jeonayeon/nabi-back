package com.nabi.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.SubjectPlanDto;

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
@Table(name = "subject_plan")
public class SubjectPlan {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "s_plan_id", nullable = false)
	private Long subjectPlanId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "subject_code", nullable = false)
	private Subject subjectCode;

	@Column(name = "target_grade", precision = 4, scale = 2)
	private BigDecimal targetGrade;

	@Column(name = "goal", columnDefinition = "TEXT")
	private String goal;

	@Column(name = "learning_strategy", columnDefinition = "TEXT")
	private String learningStrategy;

	@Column(name = "milestones", columnDefinition = "JSON")
	private String milestones;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	public SubjectPlanDto toDto() {
		return SubjectPlanDto.builder()
				.subjectPlanId(subjectPlanId)
				.subjectCode(subjectCode == null ? null : subjectCode.getSubjectCode())
				.targetGrade(targetGrade)
				.goal(goal)
				.learningStrategy(learningStrategy)
				.milestones(milestones)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}
