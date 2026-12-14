package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.Question;
import com.nabi.entity.School;
import com.nabi.entity.Subject;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuestionDto {
	private Long questionId;
	private String unitName;
	private Long ownerMemberId;
	private Long schoolId;
	private String subjectCode;
	private Integer gradeLevel;
	private String questionType;
	private String title;
	private String passage;
	private String questionText;
	private String correctAnswer;
	private String explanation;
	private Integer difficulty;
	private String sourceType;
	private Boolean isActive;
	private String reviewStatus;
	private String rejectReason;
	private Long reviewedBy;
	private LocalDateTime reviewedAt;
	private LocalDateTime createdAt;
	private String hint1;
	private String hint2;
	private String hint3;
	private String choices;
	private Long parentQuestionId;
	
	// 추가
	private String schoolName;
	private String subjectName;
	
	

	public Question toEntity() {
		return Question.builder()
				.questionId(questionId)
				.unitName(unitName)
				.ownerMember(ownerMemberId == null ? null : Member.builder().memberId(ownerMemberId).build())
				.school(schoolId == null ? null : School.builder().schoolId(schoolId).build())
				.subjectCode(subjectCode == null ? null : Subject.builder().subjectCode(subjectCode).build())
				.gradeLevel(gradeLevel)
				.questionType(questionType)
				.title(title)
				.passage(passage)
				.questionText(questionText)
				.correctAnswer(correctAnswer)
				.explanation(explanation)
				.difficulty(difficulty)
				.sourceType(sourceType)
				.isActive(isActive)
				.reviewStatus(reviewStatus)
				.rejectReason(rejectReason)
				.reviewedBy(reviewedBy == null ? null : Member.builder().memberId(reviewedBy).build())
				.reviewedAt(reviewedAt)
				.createdAt(createdAt)
				.hint1(hint1)
				.hint2(hint2)
				.hint3(hint3)
				.choices(choices)
				.parentQuestion(parentQuestionId == null ? null : Question.builder().questionId(parentQuestionId).build())
				.build();
	}
}
