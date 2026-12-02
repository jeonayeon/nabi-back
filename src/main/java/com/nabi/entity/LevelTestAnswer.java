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

import com.nabi.dto.LevelTestAnswerDto;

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
@Table(name = "level_test_answer")
public class LevelTestAnswer {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "answer_id", nullable = false)
	private Long answerId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "session_question_id", nullable = false)
	private LevelTestSessionQuestion sessionQuestion;

	@Column(name = "student_answer", columnDefinition = "LONGTEXT")
	private String studentAnswer;

	@Column(name = "is_correct", columnDefinition = "BOOLEAN")
	private Boolean isCorrect;

	@Column(name = "score", precision = 7, scale = 2)
	private BigDecimal score;

	@Column(name = "answered_at")
	private LocalDateTime answeredAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "question_id", nullable = false)
	private Question question;

	public LevelTestAnswerDto toDto() {
		return LevelTestAnswerDto.builder()
				.answerId(answerId)
				.sessionQuestionId(sessionQuestion == null ? null : sessionQuestion.getSessionQuestionId())
				.studentAnswer(studentAnswer)
				.isCorrect(isCorrect)
				.score(score)
				.answeredAt(answeredAt)
				.questionId(question == null ? null : question.getQuestionId())
				.build();
	}
}
