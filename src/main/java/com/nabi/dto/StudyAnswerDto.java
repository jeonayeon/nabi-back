package com.nabi.dto;

import com.nabi.entity.StudyAnswer;
import com.nabi.entity.StudyAttempt;
import com.nabi.entity.StudyProblem;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudyAnswerDto {
	private Long answerId;
	private Long attemptId;
	private Long studyProblemId;
	private Integer choice;
	private String answerStatus;
	private Boolean isCorrect;
	private Integer hintLevel;
	private Boolean inWrongNote;

	public StudyAnswer toEntity() {
		return StudyAnswer.builder()
				.answerId(answerId)
				.attempt(attemptId == null ? null : StudyAttempt.builder().attemptId(attemptId).build())
				.studyProblem(studyProblemId == null ? null : StudyProblem.builder().studyProblemId(studyProblemId).build())
				.choice(choice)
				.answerStatus(answerStatus)
				.isCorrect(isCorrect)
				.hintLevel(hintLevel)
				.inWrongNote(inWrongNote)
				.build();
	}
}
