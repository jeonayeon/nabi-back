package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Card;

public interface CardRepository extends JpaRepository<Card, Long> {

    // 회원별 활성 결제 수단 조회
    // 기본 카드 우선, 최신 등록 순서
    List<Card>
        findByMember_MemberIdAndStatusAndDeletedAtIsNullOrderByIsDefaultDescCardIdDesc(
            Long memberId,
            String status);
}