package com.nabi.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.CreditBalance;

public interface CreditBalanceRepository extends JpaRepository<CreditBalance, Long> {

    Optional<CreditBalance> findByMember_MemberIdAndFreeWalletTrue(Long memberId);

    // 회원별 크레딧 지급 이력 조회
    List<CreditBalance> findByMember_MemberIdOrderByPeriodStartDesc(
            Long memberId);

    // 현재 유효한 크레딧 잔액 조회
    Optional<CreditBalance>
        findFirstByMember_MemberIdAndPeriodStartLessThanEqualAndPeriodEndGreaterThanOrderByPeriodStartDesc(
            Long memberId,
            LocalDateTime periodStart,
            LocalDateTime periodEnd);
    
    // 회원별 특정 지급 기간의 크레딧 조회
    Optional<CreditBalance> findByMember_MemberIdAndPeriodStart(
            Long memberId,
            LocalDateTime periodStart);

}