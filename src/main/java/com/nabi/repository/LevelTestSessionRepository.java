package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.LevelTestSession;

public interface LevelTestSessionRepository
        extends JpaRepository<LevelTestSession, Long> {

    // ========================================
    // 1. 회원별 레벨테스트 완료 여부 확인
    // ========================================
    boolean existsByMember_MemberIdAndStatusAndCompletedAtIsNotNull(
            Long memberId,
            String status
    );

}