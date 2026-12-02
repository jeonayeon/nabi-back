package com.nabi.entity;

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

import com.nabi.dto.WrongNoteDto;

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
@Table(name = "wrong_note")
public class WrongNote {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "wrong_note_id", nullable = false)
	private Long wrongNoteId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "study_answer_id")
	private StudyAnswer studyAnswer;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "grading_result_id")
	private GradingResult gradingResult;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "level_test_answer_id")
	private LevelTestAnswer levelTestAnswer;

	@Column(name = "unit_name", length = 200)
	private String unitName;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "subject_code")
	private Subject subjectCode;

	@Column(name = "question_snapshot", nullable = false, columnDefinition = "JSON")
	private String questionSnapshot;

	@Column(name = "original_answer", columnDefinition = "LONGTEXT")
	private String originalAnswer;

	@Column(name = "correct_answer", columnDefinition = "LONGTEXT")
	private String correctAnswer;

	@Column(name = "explanation", columnDefinition = "LONGTEXT")
	private String explanation;

	@ColumnDefault("0")
	@Column(name = "retry_count", nullable = false)
	private Integer retryCount;

	@ColumnDefault("'ACTIVE'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	@Column(name = "reason_type", length = 30)
	private String reasonType;

	@Column(name = "error_analysis", columnDefinition = "TEXT")
	private String errorAnalysis;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (retryCount == null) retryCount = 0;
		if (status == null) status = "ACTIVE";
	}

	public WrongNoteDto toDto() {
		return WrongNoteDto.builder()
				.wrongNoteId(wrongNoteId)
				.memberId(member == null ? null : member.getMemberId())
				.studyAnswerId(studyAnswer == null ? null : studyAnswer.getAnswerId())
				.gradingResultId(gradingResult == null ? null : gradingResult.getResultId())
				.levelTestAnswerId(levelTestAnswer == null ? null : levelTestAnswer.getAnswerId())
				.unitName(unitName)
				.subjectCode(subjectCode == null ? null : subjectCode.getSubjectCode())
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
