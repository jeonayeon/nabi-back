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

import com.nabi.dto.QuestionDto;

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
@Table(name = "question")
public class Question {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "question_id", nullable = false)
	private Long questionId;

	@Column(name = "unit_name", length = 200)
	private String unitName;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "owner_member_id")
	private Member ownerMember;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "school_id")
	private School school;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "subject_code", nullable = false)
	private Subject subjectCode;

	@Column(name = "grade_level", columnDefinition = "TINYINT")
	private Integer gradeLevel;

	@Column(name = "question_type", length = 25, nullable = false)
	private String questionType;

	@Column(name = "title", length = 200)
	private String title;

	@Column(name = "passage", columnDefinition = "LONGTEXT")
	private String passage;

	@Column(name = "question_text", nullable = false, columnDefinition = "LONGTEXT")
	private String questionText;

	@Column(name = "correct_answer", columnDefinition = "LONGTEXT")
	private String correctAnswer;

	@Column(name = "explanation", columnDefinition = "LONGTEXT")
	private String explanation;

	@Column(name = "difficulty", columnDefinition = "TINYINT")
	private Integer difficulty;

	@Column(name = "source_type", length = 25, nullable = false)
	private String sourceType;

	@ColumnDefault("true")
	@Column(name = "is_active", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean isActive;

	@Column(name = "review_status", length = 20)
	private String reviewStatus;

	@Column(name = "reject_reason", columnDefinition = "TEXT")
	private String rejectReason;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "reviewed_by")
	private Member reviewedBy;

	@Column(name = "reviewed_at")
	private LocalDateTime reviewedAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "hint1", columnDefinition = "TEXT")
	private String hint1;

	@Column(name = "hint2", columnDefinition = "TEXT")
	private String hint2;

	@Column(name = "hint3", columnDefinition = "TEXT")
	private String hint3;

	@Column(name = "choices", columnDefinition = "LONGTEXT")
	private String choices;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "parent_question_id")
	private Question parentQuestion;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (isActive == null) isActive = true;
	}
	

	public QuestionDto toDto() {
		return QuestionDto.builder()
				.questionId(questionId)
				.unitName(unitName)
				.ownerMemberId(ownerMember == null ? null : ownerMember.getMemberId())
				.schoolId(school == null ? null : school.getSchoolId())
				.subjectCode(subjectCode == null ? null : subjectCode.getSubjectCode())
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
				.reviewedBy(reviewedBy == null ? null : reviewedBy.getMemberId())
				.reviewedAt(reviewedAt)
				.createdAt(createdAt)
				.hint1(hint1)
				.hint2(hint2)
				.hint3(hint3)
				.choices(choices)
				.parentQuestionId(parentQuestion == null ? null : parentQuestion.getQuestionId())
				.schoolName(school == null ? null : school.getName())
				.subjectName(subjectCode == null ? null : subjectCode.getName())
				.build();
	}
}
