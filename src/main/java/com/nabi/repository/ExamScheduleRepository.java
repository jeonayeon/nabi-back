package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.ExamSchedule;

public interface ExamScheduleRepository extends JpaRepository<ExamSchedule, Long> {
	//멤버 아이디, 날짜 안 지난거, 
	
	// 일정 수정, 삭제
	Optional<ExamSchedule> findByScheduleIdAndMember_MemberId(Long scheduleId, Long memberId);
	// 각 시험 일정
	List<ExamSchedule> findByMember_MemberIdOrderByStartDateAsc(Long memberId);
}
