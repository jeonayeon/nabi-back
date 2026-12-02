package com.nabi.dto;

import java.time.LocalDate;

import com.nabi.entity.ExamSchedule;
import com.nabi.entity.ExamScheduleSubject;
import com.nabi.entity.Member;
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
public class ExamScheduleSubjectDto {
	private Long examSubjectId;
	private Long memberId;
	private Long scheduleId;
	private String subjectCode;
	private String subjectName;
	private Long schoolId;
	private String examName;
	private String examType;
	private Integer grade;
	private LocalDate examDate;

	public ExamScheduleSubject toEntity() {
		return ExamScheduleSubject.builder()
				.examSubjectId(examSubjectId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.schedule(scheduleId == null ? null : ExamSchedule.builder().scheduleId(scheduleId).build())
				.subjectCode(subjectCode == null ? null : Subject.builder().subjectCode(subjectCode).build())
				.subjectName(subjectName)
				.school(schoolId == null ? null : School.builder().schoolId(schoolId).build())
				.examName(examName)
				.examType(examType)
				.grade(grade)
				.examDate(examDate)
				.build();
	}
}
