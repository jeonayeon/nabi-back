package com.nabi.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.SubmissionFile;
import com.nabi.entity.SubmittedQuestion;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SubmittedQuestionDto {
	private Long questionId;
	private Long submissionId;
	private Long fileId;
	private Long parentQuestionId;
	private String unitName;
	private String questionNo;
	private Integer sortNo;
	private String questionType;
	private String passage;
	private String questionText;
	private String choices;
	private String studentAnswer;
	private String studentSolution;
	private String imageRegion;
	private BigDecimal recognitionConfidence;
	private Boolean needsReview;
	private String reviewReason;
	private LocalDateTime reviewedAt;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;
	// 학생 답안 인식 상태
	private String answerStatus;

	// 학생 답안 인식 실패 원인
	private String answerFailureType;

	// 학생 풀이 과정 인식 상태
	private String solutionStatus;

	// 학생 풀이 과정 인식 실패 원인
	private String solutionFailureType;

	// 인식 재검사 누적 횟수
	private Integer recognitionRetryCount;
	
	// 재검사 진행 중 여부
	private Boolean recognitionRetryInProgress;
	
	// 개별 문항 AI 인식 재검사 가능 여부
	private Boolean canRetryRecognition;

	public SubmittedQuestion toEntity() {
		return SubmittedQuestion.builder()
				.questionId(questionId)
				.submission(submissionId == null ? null : ProblemSubmission.builder().submissionId(submissionId).build())
				.file(fileId == null ? null : SubmissionFile.builder().fileId(fileId).build())
				.parentQuestion(parentQuestionId == null ? null : SubmittedQuestion.builder().questionId(parentQuestionId).build())
				.unitName(unitName)
				.questionNo(questionNo)
				.sortNo(sortNo)
				.questionType(questionType)
				.passage(passage)
				.questionText(questionText)
				.choices(choices)
				.studentAnswer(studentAnswer)
				.answerStatus(answerStatus)
				.answerFailureType(answerFailureType)
				// 학생 풀이 과정 변환 (누락 코드 추가)
				.studentSolution(studentSolution)
				.solutionStatus(solutionStatus)
				.solutionFailureType(solutionFailureType)
				.recognitionRetryCount(
				    recognitionRetryCount == null
				        ? 0
				        : recognitionRetryCount
				)
				.recognitionRetryInProgress(
					Boolean.TRUE.equals(recognitionRetryInProgress)
				)
				.imageRegion(imageRegion)
				.recognitionConfidence(recognitionConfidence)
				.needsReview(needsReview)
				.reviewReason(reviewReason)
				.reviewedAt(reviewedAt)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}
