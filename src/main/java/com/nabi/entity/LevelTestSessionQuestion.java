package com.nabi.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import com.nabi.dto.LevelTestSessionQuestionDto;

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
@Table(name = "level_test_session_question")
public class LevelTestSessionQuestion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "session_question_id", nullable = false)
	private Long sessionQuestionId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "session_id", nullable = false)
	private LevelTestSession session;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "question_id", nullable = false)
	private Question question;

	@Column(name = "question_order", nullable = false)
	private Integer questionOrder;

	public LevelTestSessionQuestionDto toDto() {
		return LevelTestSessionQuestionDto.builder()
				.sessionQuestionId(sessionQuestionId)
				.sessionId(session == null ? null : session.getSessionId())
				.questionId(question == null ? null : question.getQuestionId())
				.questionOrder(questionOrder)
				.build();
	}
}
