package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.GradingResult;
import com.nabi.entity.LevelTestAnswer;
import com.nabi.entity.Member;
import com.nabi.entity.StudyAnswer;
import com.nabi.entity.Subject;
import com.nabi.entity.WrongNote;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WrongNoteDto {
	private Long wrongNoteId;
	private Long memberId;
	private Long studyAnswerId;
	private Long gradingResultId;
	private Long levelTestAnswerId;
	private String unitName;
	private String subjectCode;
	private String questionSnapshot;
	private String originalAnswer;
	private String correctAnswer;
	private String explanation;
	private Integer retryCount;
	private String status;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;
	private String reasonType;
	private String errorAnalysis;

	public WrongNote toEntity() {
		return WrongNote.builder()
				.wrongNoteId(wrongNoteId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.studyAnswer(studyAnswerId == null ? null : StudyAnswer.builder().answerId(studyAnswerId).build())
				.gradingResult(gradingResultId == null ? null : GradingResult.builder().resultId(gradingResultId).build())
				.levelTestAnswer(levelTestAnswerId == null ? null : LevelTestAnswer.builder().answerId(levelTestAnswerId).build())
				.unitName(unitName)
				.subjectCode(subjectCode == null ? null : Subject.builder().subjectCode(subjectCode).build())
				.questionSnapshot(questionSnapshot)
				.originalAnswer(originalAnswer)
				.correctAnswer(correctAnswer)
				.explanation(explanation)
				.retryCount(retryCount)
				.status(status)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.reasonType(reasonType)
				.errorAnalysis(errorAnalysis)
				.build();
	}
}
