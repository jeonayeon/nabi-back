package com.nabi.entity;

import java.time.LocalDate;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import com.nabi.dto.ExamScheduleSubjectDto;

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
@Table(name = "exam_schedule_subject")
public class ExamScheduleSubject {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "exam_subject_id", nullable = false)
	private Long examSubjectId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "schedule_id", nullable = false)
	private ExamSchedule schedule;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "subject_code", nullable = false)
	private Subject subjectCode;

	@Column(name = "subject_name", length = 100, nullable = false)
	private String subjectName;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "school_id")
	private School school;

	@Column(name = "exam_name", length = 100, nullable = false)
	private String examName;

	@Column(name = "exam_type", length = 20, nullable = false)
	private String examType;

	@Column(name = "grade", columnDefinition = "TINYINT")
	private Integer grade;

	@Column(name = "exam_date")
	private LocalDate examDate;

	public ExamScheduleSubjectDto toDto() {
		return ExamScheduleSubjectDto.builder()
				.examSubjectId(examSubjectId)
				.memberId(member == null ? null : member.getMemberId())
				.scheduleId(schedule == null ? null : schedule.getScheduleId())
				.subjectCode(subjectCode == null ? null : subjectCode.getSubjectCode())
				.subjectName(subjectName)
				.schoolId(school == null ? null : school.getSchoolId())
				.examName(examName)
				.examType(examType)
				.grade(grade)
				.examDate(examDate)
				.build();
	}
}
