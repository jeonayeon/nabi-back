package com.nabi.repository;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.PlanWeekCheck;

public interface PlanWeekCheckRepository extends JpaRepository<PlanWeekCheck, Long> {
	boolean existsByPlan_PlanIdAndStatus(Long planId, String status);

	// [주간 점검] 이 플랜의 그 주(월요일) 점검. 한 주에 하나만 만들지만 혹시 여럿이면 가장 최근 것
	Optional<PlanWeekCheck> findFirstByPlan_PlanIdAndWeekStartOrderByCheckIdDesc(Long planId, LocalDate weekStart);
}
