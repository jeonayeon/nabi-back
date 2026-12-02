package com.nabi.entity;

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

import com.nabi.dto.StudyAttemptDto;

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
@Table(name = "study_attempt")
public class StudyAttempt {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "attempt_id", nullable = false)
	private Long attemptId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "study_id", nullable = false)
	private Study study;

	@Column(name = "attempt_type", length = 10, nullable = false)
	private String attemptType;

	@Column(name = "attempt_no", nullable = false)
	private Integer attemptNo;

	@ColumnDefault("CURRENT_TIMESTAMP")
	@Column(name = "started_at", nullable = false)
	private LocalDateTime startedAt;

	@Column(name = "submitted_at")
	private LocalDateTime submittedAt;

	@Column(name = "ai_diagnosis", columnDefinition = "TEXT")
	private String aiDiagnosis;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (startedAt == null) startedAt = LocalDateTime.now();
	}

	public StudyAttemptDto toDto() {
		return StudyAttemptDto.builder()
				.attemptId(attemptId)
				.studyId(study == null ? null : study.getStudyId())
				.attemptType(attemptType)
				.attemptNo(attemptNo)
				.startedAt(startedAt)
				.submittedAt(submittedAt)
				.aiDiagnosis(aiDiagnosis)
				.build();
	}
}
