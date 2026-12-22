package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Membership;

public interface MembershipRepository extends JpaRepository<Membership, Long> {

    // 이용 가능한 전체 요금제 조회
    List<Membership> findByIsUseTrueOrderByDurationMonthsAscMembershipIdAsc();

    // 회원 등급 및 이용 기간에 해당하는 요금제 조회
    Optional<Membership> findByTypeAndDurationMonthsAndIsUseTrue(
            String type, Integer durationMonths);
    
}