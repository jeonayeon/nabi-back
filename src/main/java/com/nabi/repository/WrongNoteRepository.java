package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.WrongNote;

public interface WrongNoteRepository extends JpaRepository<WrongNote, Long> {

    // 1. 동일 채점 결과의 오답노트 존재 여부 확인
    boolean existsByGradingResult_ResultId(Long resultId);

    // 2. 채점 결과 ID로 오답노트 조회
    Optional<WrongNote> findByGradingResult_ResultId(Long resultId);

    // 3. 회원별 전체 오답노트 최신순 조회
    List<WrongNote> findByMember_MemberIdOrderByCreatedAtDesc(
            Long memberId
    );

    // 4. 회원별 상태에 따른 오답노트 조회
    List<WrongNote> findByMember_MemberIdAndStatusOrderByCreatedAtDesc(
            Long memberId,
            String status
    );

    // 5. 회원별 과목에 따른 오답노트 조회
    List<WrongNote> findByMember_MemberIdAndSubjectCode_SubjectCodeOrderByCreatedAtDesc(
            Long memberId,
            String subjectCode
    );

    // 6. 회원 소유 오답노트 상세 조회
    Optional<WrongNote> findByWrongNoteIdAndMember_MemberId(
            Long wrongNoteId,
            Long memberId
    );

    // 7. 회원별 상태에 따른 오답노트 개수 조회
    long countByMember_MemberIdAndStatus(
            Long memberId,
            String status
    );
    
	// ========================================
    // 오답 재풀이 대상 조회 및 쓰기 잠금
	// ========================================
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query(
	    "SELECT w FROM WrongNote w " +
	    "WHERE w.wrongNoteId = :wrongNoteId " +
	    "AND w.member.memberId = :memberId"
	)
	Optional<WrongNote> findByIdAndMemberIdForUpdate(
         @Param("wrongNoteId") Long wrongNoteId,
         @Param("memberId") Long memberId
	);
	
	// ========================================
	// 레벨테스트 오답노트 중복 등록 방지
	// ========================================
	boolean existsByLevelTestAnswer_AnswerId(
	        Long answerId
	);

	Optional<WrongNote> findByLevelTestAnswer_AnswerId(
	        Long answerId
	);
}