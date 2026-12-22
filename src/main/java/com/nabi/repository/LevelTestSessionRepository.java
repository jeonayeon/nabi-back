package com.nabi.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    // 복수 과목 시험도 전체 응시 횟수에는 한 번만 포함한다.
    long countByMember_MemberIdAndStatusIn(Long memberId, List<String> statuses);

    // 제출한 시험만 집계하고 복수 과목 시험은 해당하는 각 과목에 포함한다.
    String SUBJECT_FILTER = " FROM level_test_session s WHERE s.member_id = :memberId "
            + "AND s.status IN ('SUBMITTED', 'ANALYZING', 'COMPLETED') "
            + "AND JSON_CONTAINS(s.subjects_json, JSON_QUOTE(:subject)) = 1 ";
    String RECENT_FIRST = " ORDER BY s.started_at DESC, s.session_id DESC";

    @Query(value = "SELECT s.*" + SUBJECT_FILTER + RECENT_FIRST,
           countQuery = "SELECT COUNT(*)" + SUBJECT_FILTER, nativeQuery = true)
    Page<LevelTestSession> findSubjectHistory(
            @Param("memberId") Long memberId, @Param("subject") String subject,
            Pageable pageable);

    // 비교 대상이 첫 페이지보다 오래된 경우에도 동일 학년·목표·해당 과목 범위로 찾는다.
    @Query(value = "SELECT s.*" + SUBJECT_FILTER
            + "AND s.session_id <> :latestId AND s.grade_level = :grade "
            + "AND JSON_UNQUOTE(JSON_EXTRACT(s.scope_json, '$.goal')) = :goal "
            + "AND JSON_UNQUOTE(JSON_EXTRACT(s.scope_json, CONCAT('$.scopes.', :subject))) = :scope "
            + RECENT_FIRST + " LIMIT 1", nativeQuery = true)
    Optional<LevelTestSession> findPreviousSubjectTest(
            @Param("memberId") Long memberId, @Param("subject") String subject,
            @Param("latestId") Long latestId, @Param("grade") Integer grade,
            @Param("goal") String goal, @Param("scope") String scope);
}
