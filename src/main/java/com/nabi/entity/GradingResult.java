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
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import com.nabi.dto.GradingResultDto;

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
@Table(name = "grading_result")
public class GradingResult {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "result_id", nullable = false)
	private Long resultId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "attempt_id", nullable = false)
	private GradingAttempt attempt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "question_id", nullable = false)
	private SubmittedQuestion question;

	@Column(name = "unit_name", length = 200)
	private String unitName;

	@Column(name = "question_snapshot", nullable = false, columnDefinition = "JSON")
	private String questionSnapshot;

	@Column(name = "student_answer", columnDefinition = "LONGTEXT")
	private String studentAnswer;

	@Column(name = "correct_answer", columnDefinition = "LONGTEXT")
	private String correctAnswer;

	@Column(name = "explanation", columnDefinition = "LONGTEXT")
	private String explanation;

	@Column(name = "is_correct", columnDefinition = "BOOLEAN")
	private Boolean isCorrect;

	@Column(name = "score", precision = 7, scale = 2)
	private BigDecimal score;

	@Column(name = "feedback", columnDefinition = "TEXT")
	private String feedback;

	@ColumnDefault("'PENDING'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (status == null) status = "PENDING";
	}

	public GradingResultDto toDto() {
		return GradingResultDto.builder()
				.resultId(resultId)
				.attemptId(attempt == null ? null : attempt.getAttemptId())
				.questionId(question == null ? null : question.getQuestionId())
				.unitName(unitName)
				.questionSnapshot(questionSnapshot)
				.studentAnswer(studentAnswer)
				.correctAnswer(correctAnswer)
				.explanation(explanation)
				.isCorrect(isCorrect)
				.score(score)
				.feedback(feedback)
				.status(status)
				.createdAt(createdAt)
				.build();
	}
}
