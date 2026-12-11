package com.nabi.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.ExamScheduleSubject;

public interface ExamScheduleSubjectRepository extends JpaRepository<ExamScheduleSubject, Long> {
	// 과목 일정 수정, 삭제
	Optional<ExamScheduleSubject> findByExamSubjectIdAndMember_MemberId(Long examSubjectId, Long memberId);
	// 각 시험의 과목 일정
	List<ExamScheduleSubject> findBySchedule_ScheduleIdOrderByExamDateAsc(Long scheduleId);
	// 주간 화면: 그 주(월~일)에 있는 과목 시험
	List<ExamScheduleSubject> findBySchedule_ScheduleIdAndExamDateBetweenOrderByExamDateAsc(Long scheduleId, LocalDate start, LocalDate end);
}
