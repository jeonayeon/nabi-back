package com.nabi.repository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.GradingResult;

public interface GradingResultRepository
        extends JpaRepository<GradingResult, Long> {

    // ========================================
    // 1. 채점 시도별 전체 문항 결과 조회
    // ========================================

    List<GradingResult>
        findByAttempt_AttemptIdOrderByQuestion_SortNoAsc(
            Long attemptId
        );


    // ========================================
    // 2. 특정 문항의 채점 결과 조회
    // ========================================

    Optional<GradingResult>
        findByAttempt_AttemptIdAndQuestion_QuestionId(
            Long attemptId,
            Long questionId
        );


    // ========================================
    // 3. 문항별 채점 결과 존재 여부 확인
    // ========================================

    boolean existsByAttempt_AttemptIdAndQuestion_QuestionId(
        Long attemptId,
        Long questionId
    );


    // ========================================
    // 4. 전체 채점 문항 수 조회
    // ========================================

    long countByAttempt_AttemptId(
        Long attemptId
    );


    // ========================================
    // 5. 정답 문항 수 조회
    // ========================================

    long countByAttempt_AttemptIdAndIsCorrectTrue(
        Long attemptId
    );


    // ========================================
    // 6. 오답 문항 수 조회
    // ========================================

    long countByAttempt_AttemptIdAndIsCorrectFalse(
        Long attemptId
    );


    // ========================================
    // 7. 오답 문항 목록 조회
    // ========================================

    List<GradingResult>
        findByAttempt_AttemptIdAndIsCorrectFalseOrderByQuestion_SortNoAsc(
            Long attemptId
        );
    
	 // ========================================
	 // 8. 회원별 학습 통계 조회
	 // 최초 성공 채점 결과만 집계
	 // ========================================
	
	 @Query(
	     value =
	         "SELECT a.finished_at, " +
	         "COUNT(*) AS solved_count, " +
	         "SUM(CASE WHEN r.is_correct = 1 " +
	         "THEN 1 ELSE 0 END) AS correct_count " +
	
	         "FROM grading_result r " +
	         "JOIN grading_attempt a " +
	         "ON r.attempt_id = a.attempt_id " +
	
	         "JOIN problem_submission p " +
	         "ON a.submission_id = p.submission_id " +
	
	         "WHERE p.member_id = :memberId " +
	         "AND a.status = 'SUCCESS' " +
	         "AND r.status = 'SUCCESS' " +
	         "AND r.is_correct IS NOT NULL " +
	
	         "AND a.finished_at >= :startDateTime " +
	         "AND a.finished_at < :endDateTime " +
	
	         "AND NOT EXISTS ( " +
	         "    SELECT 1 " +
	         "    FROM grading_result old_r " +
	         "    JOIN grading_attempt old_a " +
	         "    ON old_r.attempt_id = old_a.attempt_id " +
	
	         "    WHERE old_a.submission_id = a.submission_id " +
	         "    AND old_r.question_id = r.question_id " +
	         "    AND old_a.status = 'SUCCESS' " +
	         "    AND old_r.status = 'SUCCESS' " +
	         "    AND old_r.is_correct IS NOT NULL " +
	         "    AND (old_a.finished_at < a.finished_at " +
	         "         OR (old_a.finished_at = a.finished_at " +
	         "             AND old_a.attempt_id < a.attempt_id)) " +
	         ") " +
	
	         "GROUP BY a.finished_at " +
	         "ORDER BY a.finished_at ASC",
	     nativeQuery = true
	 )
	 List<Object[]> findLearningStatistics(
	     @Param("memberId") Long memberId,
	     @Param("startDateTime") LocalDateTime startDateTime,
	     @Param("endDateTime") LocalDateTime endDateTime
	 );
	 
	// ========================================
	// 9. 회원별 단원 약점 분석 조회
	// 최초 성공 채점 결과 및 오답노트 상태
	// ========================================

	@Query(
	    value =
	        "SELECT " +
	        "    p.subject_code, " +
	        "    r.unit_name, " +
	        "    r.is_correct, " +
	        "    w.wrong_note_id, " +
	        "    w.status, " +
	        "    w.retry_count " +

	        "FROM grading_result r " +

	        "JOIN grading_attempt a " +
	        "ON r.attempt_id = a.attempt_id " +

	        "JOIN problem_submission p " +
	        "ON a.submission_id = p.submission_id " +

	        "LEFT JOIN wrong_note w " +
	        "ON w.grading_result_id = r.result_id " +
	        "AND w.member_id = :memberId " +

	        "WHERE p.member_id = :memberId " +

	        "AND a.status = 'SUCCESS' " +
	        "AND a.finished_at IS NOT NULL " +
	        "AND r.status = 'SUCCESS' " +
	        "AND r.is_correct IS NOT NULL " +

	        "AND r.unit_name IS NOT NULL " +
	        "AND TRIM(r.unit_name) <> '' " +

	        "AND NOT EXISTS ( " +

	        "    SELECT 1 " +
	        "    FROM grading_result old_r " +

	        "    JOIN grading_attempt old_a " +
	        "    ON old_r.attempt_id = old_a.attempt_id " +

	        "    WHERE old_a.submission_id = a.submission_id " +
	        "    AND old_r.question_id = r.question_id " +

	        "    AND old_a.status = 'SUCCESS' " +
	        "    AND old_r.status = 'SUCCESS' " +
	        "    AND old_r.is_correct IS NOT NULL " +

	        "    AND ( " +
	        "        old_a.finished_at < a.finished_at " +
	        "        OR ( " +
	        "            old_a.finished_at = a.finished_at " +
	        "            AND old_a.attempt_id < a.attempt_id " +
	        "        ) " +
	        "    ) " +

	        ") " +

	        "ORDER BY p.subject_code, r.unit_name, " +
	        "r.result_id",

	    nativeQuery = true
	)
	List<Object[]> findWeaknessStatistics(
	    @Param("memberId") Long memberId
	);

}