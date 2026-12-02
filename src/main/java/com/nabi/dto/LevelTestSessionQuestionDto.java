package com.nabi.dto;

import com.nabi.entity.LevelTestSession;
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
public class LevelTestSessionQuestionDto {
	private Long sessionQuestionId;
	private Long sessionId;
	private Long questionId;
	private Integer questionOrder;

	public LevelTestSessionQuestion toEntity() {
		return LevelTestSessionQuestion.builder()
				.sessionQuestionId(sessionQuestionId)
				.session(sessionId == null ? null : LevelTestSession.builder().sessionId(sessionId).build())
				.question(questionId == null ? null : Question.builder().questionId(questionId).build())
				.questionOrder(questionOrder)
				.build();
	}
}
