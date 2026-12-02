package com.nabi.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nabi.entity.LevelTestAnswer;
import com.nabi.entity.LevelTestSessionQuestion;
import com.nabi.entity.Question;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LevelTestAnswerDto {
	private Long answerId;
	private Long sessionQuestionId;
	private String studentAnswer;
	private Boolean isCorrect;
	private BigDecimal score;
	private LocalDateTime answeredAt;
	private Long questionId;

	public LevelTestAnswer toEntity() {
		return LevelTestAnswer.builder()
				.answerId(answerId)
				.sessionQuestion(sessionQuestionId == null ? null : LevelTestSessionQuestion.builder().sessionQuestionId(sessionQuestionId).build())
				.studentAnswer(studentAnswer)
				.isCorrect(isCorrect)
				.score(score)
				.answeredAt(answeredAt)
				.question(questionId == null ? null : Question.builder().questionId(questionId).build())
				.build();
	}
}
