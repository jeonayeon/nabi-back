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

import com.nabi.dto.GradingAttemptDto;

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
@Table(name = "grading_attempt")
public class GradingAttempt {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "attempt_id", nullable = false)
	private Long attemptId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "submission_id", nullable = false)
	private ProblemSubmission submission;

	@Column(name = "request_key", length = 100, nullable = false)
	private String requestKey;

	@ColumnDefault("'PENDING'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@ColumnDefault("CURRENT_TIMESTAMP")
	@Column(name = "started_at", nullable = false)
	private LocalDateTime startedAt;

	@Column(name = "finished_at")
	private LocalDateTime finishedAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (status == null) status = "PENDING";
		if (startedAt == null) startedAt = LocalDateTime.now();
	}

	public GradingAttemptDto toDto() {
		return GradingAttemptDto.builder()
				.attemptId(attemptId)
				.submissionId(submission == null ? null : submission.getSubmissionId())
				.requestKey(requestKey)
				.status(status)
				.startedAt(startedAt)
				.finishedAt(finishedAt)
				.build();
	}
}
