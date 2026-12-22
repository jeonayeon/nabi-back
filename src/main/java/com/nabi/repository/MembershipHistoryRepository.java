package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

import com.nabi.entity.MembershipHistory;

public interface MembershipHistoryRepository
        extends JpaRepository<MembershipHistory, Long> {

    // 중복 결제 방지 식별키 조회
    Optional<MembershipHistory> findByIdempotencyKey(
            String idempotencyKey);

    // 회원별 결제 내역 조회
    List<MembershipHistory> findByMember_MemberIdOrderByHistoryIdDesc(
            Long memberId);

    // 본인 결제 내역 상세 조회
    Optional<MembershipHistory> findByHistoryIdAndMember_MemberId(
            Long historyId,
            Long memberId);

    List<MembershipHistory> findByMember_MemberIdAndPayTypeAndStatus(
            Long memberId, String payType, String status);

    List<MembershipHistory> findTop100ByPayTypeOrderByHistoryIdDesc(String payType);

    boolean existsByMember_MemberIdAndPayTypeAndTypeAndStatus(
            Long memberId, String payType, String type, String status);
}
