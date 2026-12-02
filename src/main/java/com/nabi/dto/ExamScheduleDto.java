package com.nabi.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.nabi.entity.ExamSchedule;
import com.nabi.entity.Member;
import com.nabi.entity.School;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExamScheduleDto {
	private Long scheduleId;
	private Long memberId;
	private Long schoolId;
	private String examName;
	private String examType;
	private Integer grade;
	private LocalDate startDate;
	private LocalDate endDate;
	private LocalDateTime createdAt;

	public ExamSchedule toEntity() {
		return ExamSchedule.builder()
				.scheduleId(scheduleId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.school(schoolId == null ? null : School.builder().schoolId(schoolId).build())
				.examName(examName)
				.examType(examType)
				.grade(grade)
				.startDate(startDate)
				.endDate(endDate)
				.createdAt(createdAt)
				.build();
	}
}
