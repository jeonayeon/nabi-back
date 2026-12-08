package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.entity.Plan;

public interface PlanRepository extends JpaRepository<Plan, Long> {
	boolean existsByMember_MemberIdAndPlanTypeAndStatus(Long memberId, String planType, String status);
	
	@Query("select p from Plan p where p.member.memberId = :memberId and p.status = 'ACTIVE' and planType = 'NAESIN'")
    Optional<Plan> selectNaesinActivePlan(@Param("memberId") Long memberId);
	List<Plan> findByMember_MemberIdAndPlanTypeAndStatusNotOrderByStartDateDesc(Long memberId, String planType, String status);
}