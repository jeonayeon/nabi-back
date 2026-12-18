package com.nabi.repository;

import java.util.List;
import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.LevelTestSession;

public interface LevelTestSessionRepository
        extends JpaRepository<LevelTestSession, Long> {

    // 1. 회원별 레벨테스트 완료 여부
    boolean existsByMember_MemberIdAndStatusAndCompletedAtIsNotNull(
        Long memberId,
        String status
    );


    // 2. 본인 응시 세션 조회
    Optional<LevelTestSession>
        findBySessionIdAndMember_MemberId(
            Long sessionId,
            Long memberId
        );


    // 3. 최근 진행 중인 응시 세션 조회
    Optional<LevelTestSession>
        findFirstByMember_MemberIdAndStatusOrderByStartedAtDescSessionIdDesc(
            Long memberId,
            String status
        );


    // 4. 회원별 응시 내역 조회
    List<LevelTestSession>
        findByMember_MemberIdOrderByStartedAtDescSessionIdDesc(
            Long memberId
        );


    // 5. 완료된 응시 횟수 조회
    long countByMember_MemberIdAndStatusAndCompletedAtIsNotNull(
        Long memberId,
        String status
    );
    
    // 답안 저장 및 제출 시 응시 세션 잠금
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        "SELECT s FROM LevelTestSession s "
        + "WHERE s.sessionId = :sessionId "
        + "AND s.member.memberId = :memberId"
    )
    Optional<LevelTestSession> findSessionForUpdate(
            @Param("sessionId") Long sessionId,
            @Param("memberId") Long memberId
    );
    // 자동 제출 확인 대상 조회
    @Query(
        "SELECT s.sessionId, s.member.memberId "
        + "FROM LevelTestSession s "
        + "WHERE s.status = 'IN_PROGRESS' "
        + "AND s.timerStartedAt IS NOT NULL "
        + "AND s.remainingSeconds IS NOT NULL"
    )
    List<Object[]> findAutoSubmitCandidates();
    
	// ========================================
	// 6. 회원별 AI 분석 진행 여부 확인
	// ========================================
	boolean existsByMember_MemberIdAndStatus(
	        Long memberId,
	        String status
	);
}