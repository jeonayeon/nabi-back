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

import com.nabi.dto.ProblemSubmissionDto;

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
@Table(name = "problem_submission")
public class ProblemSubmission {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "submission_id", nullable = false)
	private Long submissionId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "study_id")
	private Study study;

	@Column(name = "input_type", length = 20, nullable = false)
	private String inputType;
	
	// 직접 입력한 문제 및 학생 답안 원본
	@Column(
	    name = "original_text",
	    columnDefinition = "LONGTEXT"
	)
	private String originalText;

	@Column(name = "learning_type", length = 20, nullable = false)
	private String learningType;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "subject_code")
	private Subject subjectCode;

	@ColumnDefault("'DRAFT'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@Column(name = "confirmed_at")
	private LocalDateTime confirmedAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	@Column(name = "etc", columnDefinition = "TEXT")
	private String etc;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (status == null) status = "DRAFT";
	}

	public ProblemSubmissionDto toDto() {
		return ProblemSubmissionDto.builder()
				.submissionId(submissionId)
				.memberId(member == null ? null : member.getMemberId())
				.studyId(study == null ? null : study.getStudyId())
				.inputType(inputType)
				.learningType(learningType)
				.subjectCode(subjectCode == null ? null : subjectCode.getSubjectCode())
				.status(status)
				.confirmedAt(confirmedAt)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.etc(etc)
				.build();
	}
}
