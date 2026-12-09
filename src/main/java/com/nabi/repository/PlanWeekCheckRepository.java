package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.PlanWeekCheck;

public interface PlanWeekCheckRepository extends JpaRepository<PlanWeekCheck, Long> {
	boolean existsByPlan_PlanIdAndStatus(Long planId, String status);
}
