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
	
	// 원본 레벨테스트 세션 ID
	@Column(name = "level_test_session_id")
	private Long levelTestSessionId;

	// 원본 AI 분석 내 추천 항목 번호
	@Column(name = "level_test_recommendation_no")
	private Integer levelTestRecommendationNo;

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

	// 개념 화면(/study/concept) 내용. 처음 열 때 AI로 만들어 저장한다 (한 줄 설명, 핵심 3줄, 함정, 추천 질문 칩)
	@Column(name = "concept", columnDefinition = "JSON")
	private String concept;

	// concept를 만든 시각. null이면 아직 만들지 않은 것
	@Column(name = "concept_created_at")
	private LocalDateTime conceptCreatedAt;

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
