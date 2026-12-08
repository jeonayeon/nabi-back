package com.nabi.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Study;

public interface StudyRepository extends JpaRepository<Study, Long> {
	// StudyRepository
	List<Study> findByPlan_PlanIdAndIsActiveTrueAndStudyDateBetweenOrderByStudyDateAscStudyIdAsc(
			Long planId, LocalDate start, LocalDate end);
}
