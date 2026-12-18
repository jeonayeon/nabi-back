package com.nabi.repository;

import java.time.LocalDateTime;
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

	// 종류(NAESIN, JEONGSI)별 진행 중 플랜
	@Query("select p from Plan p where p.member.memberId = :memberId and p.status = 'ACTIVE' and planType = :planType")
	Optional<Plan> selectActivePlan(@Param("memberId") Long memberId, @Param("planType") String planType);
	List<Plan> findByMember_MemberIdAndPlanTypeAndStatusNotOrderByStartDateDesc(Long memberId, String planType, String status);

	Long countByMember_MemberId(Long memberId);
	Long countByMember_MemberIdAndCreatedAtAfter(Long memberId, LocalDateTime since);

}