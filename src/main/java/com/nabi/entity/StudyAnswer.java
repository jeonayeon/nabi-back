package com.nabi.entity;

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

import com.nabi.dto.StudyAnswerDto;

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
@Table(name = "study_answer")
public class StudyAnswer {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "answer_id", nullable = false)
	private Long answerId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "attempt_id", nullable = false)
	private StudyAttempt attempt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "study_problem_id", nullable = false)
	private StudyProblem studyProblem;

	@Column(name = "choice")
	private Integer choice;

	@ColumnDefault("'UNANSWERED'")
	@Column(name = "answer_status", length = 20, nullable = false)
	private String answerStatus;

	@Column(name = "is_correct", columnDefinition = "BOOLEAN")
	private Boolean isCorrect;

	@ColumnDefault("0")
	@Column(name = "hint_level", nullable = false, columnDefinition = "TINYINT")
	private Integer hintLevel;

	@ColumnDefault("true")
	@Column(name = "in_wrong_note", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean inWrongNote;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (answerStatus == null) answerStatus = "UNANSWERED";
		if (hintLevel == null) hintLevel = 0;
		if (inWrongNote == null) inWrongNote = true;
	}

	public StudyAnswerDto toDto() {
		return StudyAnswerDto.builder()
				.answerId(answerId)
				.attemptId(attempt == null ? null : attempt.getAttemptId())
				.studyProblemId(studyProblem == null ? null : studyProblem.getStudyProblemId())
				.choice(choice)
				.answerStatus(answerStatus)
				.isCorrect(isCorrect)
				.hintLevel(hintLevel)
				.inWrongNote(inWrongNote)
				.build();
	}
}
