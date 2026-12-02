package com.nabi.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nabi.entity.GradingAttempt;
import com.nabi.entity.GradingResult;
import com.nabi.entity.SubmittedQuestion;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GradingResultDto {
	private Long resultId;
	private Long attemptId;
	private Long questionId;
	private String unitName;
	private String questionSnapshot;
	private String studentAnswer;
	private String correctAnswer;
	private String explanation;
	private Boolean isCorrect;
	private BigDecimal score;
	private String feedback;
	private String status;
	private LocalDateTime createdAt;

	public GradingResult toEntity() {
		return GradingResult.builder()
				.resultId(resultId)
				.attempt(attemptId == null ? null : GradingAttempt.builder().attemptId(attemptId).build())
				.question(questionId == null ? null : SubmittedQuestion.builder().questionId(questionId).build())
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
