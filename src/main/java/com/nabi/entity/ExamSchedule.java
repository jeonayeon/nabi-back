package com.nabi.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.OneToMany;
import javax.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;

import com.nabi.dto.ExamScheduleDto;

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
@Table(name = "exam_schedule")
public class ExamSchedule {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "schedule_id", nullable = false)
	private Long scheduleId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id")
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "school_id")
	private School school;

	@Column(name = "exam_name", length = 100, nullable = false)
	private String examName;

	@Column(name = "exam_type", length = 20, nullable = false)
	private String examType;

	@Column(name = "grade", columnDefinition = "TINYINT")
	private Integer grade;

	@Column(name = "start_date")
	private LocalDate startDate;

	@Column(name = "end_date")
	private LocalDate endDate;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@OneToMany(mappedBy = "schedule", cascade = CascadeType.REMOVE)
	private List<ExamScheduleSubject> subjects;
	
	public ExamScheduleDto toDto() {
		return ExamScheduleDto.builder()
				.scheduleId(scheduleId)
				.memberId(member == null ? null : member.getMemberId())
				.schoolId(school == null ? null : school.getSchoolId())
				.examName(examName)
				.examType(examType)
				.grade(grade)
				.startDate(startDate)
				.endDate(endDate)
				.createdAt(createdAt)
				.build();
	}
}
