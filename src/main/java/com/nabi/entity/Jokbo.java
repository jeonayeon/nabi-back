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

import com.nabi.dto.JokboDto;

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
@Table(name = "jokbo")
public class Jokbo {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "jokbo_id", nullable = false)
	private Long jokboId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "school_id", nullable = false)
	private School school;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "year", nullable = false, columnDefinition = "SMALLINT")
	private Integer year;

	@Column(name = "semester", nullable = false, columnDefinition = "TINYINT")
	private Integer semester;

	@Column(name = "exam_type", length = 10, nullable = false)
	private String examType;

	@Column(name = "grade", nullable = false, columnDefinition = "TINYINT")
	private Integer grade;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "subject_code", nullable = false)
	private Subject subjectCode;

	@Column(name = "subject", length = 100, nullable = false)
	private String subject;

	@ColumnDefault("40")
	@Column(name = "price", nullable = false)
	private Integer price;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@ColumnDefault("false")
	@Column(name = "has_answer", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean hasAnswer;

	@ColumnDefault("'PENDING'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@Column(name = "reject_reason", columnDefinition = "TEXT")
	private String rejectReason;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "reviewed_by")
	private Member reviewedBy;

	@Column(name = "reviewed_at")
	private LocalDateTime reviewedAt;

	@ColumnDefault("0")
	@Column(name = "reward_point", nullable = false)
	private Integer rewardPoint;

	@Column(name = "file_name", nullable = false, columnDefinition = "JSON")
	private String fileName;

	@ColumnDefault("false")
	@Column(name = "has_grading", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean hasGrading;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (price == null) price = 40;
		if (hasAnswer == null) hasAnswer = false;
		if (status == null) status = "PENDING";
		if (rewardPoint == null) rewardPoint = 0;
		if (hasGrading == null) hasGrading = false;
	}

	public JokboDto toDto() {
		return JokboDto.builder()
				.jokboId(jokboId)
				.schoolId(school == null ? null : school.getSchoolId())
				.memberId(member == null ? null : member.getMemberId())
				.year(year)
				.semester(semester)
				.examType(examType)
				.grade(grade)
				.subjectCode(subjectCode == null ? null : subjectCode.getSubjectCode())
				.subject(subject)
				.price(price)
				.createdAt(createdAt)
				.hasAnswer(hasAnswer)
				.status(status)
				.rejectReason(rejectReason)
				.reviewedBy(reviewedBy == null ? null : reviewedBy.getMemberId())
				.reviewedAt(reviewedAt)
				.rewardPoint(rewardPoint)
				.fileName(fileName)
				.hasGrading(hasGrading)
				.uploaderName(member == null ? null : member.getName())
				.schoolName(school == null ? null : school.getName())
				.build();
	}
}
