package com.nabi.service.mypage;

import java.util.List;

import com.nabi.dto.ExamScheduleDto;
import com.nabi.dto.ExamScheduleSubjectDto;
import com.nabi.dto.SubjectDto;
import com.nabi.dto.mypage.ExamScheduleListDto;

public interface ExamScheduleService {
	// 시험 일정 등록
	Long regExamSchedule(ExamScheduleDto examScheduleDto) throws Exception;
	// 각 시험 과목 일정 등록
	Long regExamScheduleSubject(ExamScheduleSubjectDto examScheduleSubjectDto) throws Exception;
	// 시험 일정 수정
	void modifyExamSchedule(Long scheduleId, Long memberId, ExamScheduleDto examScheduleDto) throws Exception;
	void modifyExamScheduleSubject(Long examSubjectId, Long memberId, ExamScheduleSubjectDto examScheduleSubjectDto) throws Exception;
	// 시험 일정 삭제
	void deleteExamSchedule(Long scheduleId, Long memberId) throws Exception;
	void deleteExamScheduleSubject(Long examSubjectId, Long memberId) throws Exception;
	// 과목 목록 가져오기
	List<SubjectDto> subjectList() throws Exception;
	// 내 시험+과목 일정 가져오기
	List<ExamScheduleListDto> examScheduleList(Long memberId) throws Exception;
}
