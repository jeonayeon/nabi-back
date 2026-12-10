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
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.SubmittedQuestionDto;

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
@Table(name = "submitted_question")
public class SubmittedQuestion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "question_id", nullable = false)
	private Long questionId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "submission_id", nullable = false)
	private ProblemSubmission submission;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "file_id")
	private SubmissionFile file;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "parent_question_id")
	private SubmittedQuestion parentQuestion;

	@Column(name = "unit_name", length = 200)
	private String unitName;

	@Column(name = "question_no", length = 30, nullable = false)
	private String questionNo;

	@Column(name = "sort_no", nullable = false)
	private Integer sortNo;

	@Column(name = "question_type", length = 20)
	private String questionType;

	@Column(name = "passage", columnDefinition = "LONGTEXT")
	private String passage;

	@Column(name = "question_text", nullable = false, columnDefinition = "LONGTEXT")
	private String questionText;

	@Column(name = "choices", columnDefinition = "JSON")
	private String choices;

	@Column(name = "student_answer", columnDefinition = "LONGTEXT")
	private String studentAnswer;
	
	// 학생 답안 인식 상태
	@Column(name = "answer_status", length = 20)
	private String answerStatus;

	// 학생 답안 인식 실패 원인
	@Column(name = "answer_failure_type", length = 30)
	private String answerFailureType;

	// 학생 풀이 과정 (신규 추가)
	@Column(name = "student_solution", columnDefinition = "LONGTEXT")
	private String studentSolution;
	
	// 학생 풀이 과정 인식 상태
	@Column(name = "solution_status", length = 20)
	private String solutionStatus;

	// 학생 풀이 과정 인식 실패 원인
	@Column(name = "solution_failure_type", length = 30)
	private String solutionFailureType;

	@Column(name = "image_region", columnDefinition = "JSON")
	private String imageRegion;

	@Column(name = "recognition_confidence", precision = 5, scale = 4)
	private BigDecimal recognitionConfidence;
	
	// 문항별 인식 재검사 누적 횟수
	@Builder.Default
	@Column(name = "recognition_retry_count", nullable = false)
	private Integer recognitionRetryCount = 0;
	
	// 재검사 진행 중 여부
	@Builder.Default
	@Column(
	    name = "recognition_retry_in_progress",
	    nullable = false
	)
	private Boolean recognitionRetryInProgress = false;


	// 마지막 재검사 시작 시간
	@Column(name = "recognition_retry_started_at")
	private LocalDateTime recognitionRetryStartedAt;

	@ColumnDefault("false")
	@Column(name = "needs_review", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean needsReview;
	
	// 인식 확인 필요 사유 (신규 추가)
	@Column(name = "review_reason", columnDefinition = "TEXT")
	private String reviewReason;

	@Column(name = "reviewed_at")
	private LocalDateTime reviewedAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;
	
	@Builder.Default
	@Column(
	    name = "recognition_manual_edited",
	    nullable = false
	)
	private Boolean recognitionManualEdited = false;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (needsReview == null) needsReview = false;
		if (recognitionRetryCount == null) {
		    recognitionRetryCount = 0;
		}
		if (recognitionRetryInProgress == null) {
		    recognitionRetryInProgress = false;
		}
		if (recognitionManualEdited == null) {
		    recognitionManualEdited = false;
		}
	}

	public SubmittedQuestionDto toDto() {
		return SubmittedQuestionDto.builder()
				.questionId(questionId)
				.submissionId(submission == null ? null : submission.getSubmissionId())
				.fileId(file == null ? null : file.getFileId())
				.parentQuestionId(parentQuestion == null ? null : parentQuestion.getQuestionId())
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
				.solutionStatus(solutionStatus)
				.solutionFailureType(solutionFailureType)
				.recognitionRetryCount(recognitionRetryCount)
				// 재검사 진행 여부 반환
				.recognitionRetryInProgress(
				    Boolean.TRUE.equals(recognitionRetryInProgress)
				)
				.studentSolution(studentSolution)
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
