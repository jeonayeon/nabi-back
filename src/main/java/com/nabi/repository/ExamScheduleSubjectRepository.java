package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.ExamScheduleSubject;

public interface ExamScheduleSubjectRepository extends JpaRepository<ExamScheduleSubject, Long> {
	
}
