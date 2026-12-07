package com.nabi.dto.mypage;

import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nabi.dto.ExamScheduleSubjectDto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)   // null인 필드는 응답에서 뺌
public class ExamScheduleListDto {
	private Long scheduleId;
	private String examName;
	private String examType;
	private LocalDate startDate;
	private LocalDate endDate;
	private List<ExamScheduleSubjectDto> subjects;   // 이 시험의 과목 일정
}
