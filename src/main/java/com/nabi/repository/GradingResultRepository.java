package com.nabi.repository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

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
	// 과목별 주간 학습 통계 조회
	// 최초 성공 채점 결과만 집계
	// ========================================

	@Query(
	    value =
	        "SELECT a.finished_at, " +
	        "COUNT(*) AS solved_count, " +
	        "SUM(CASE WHEN r.is_correct = 1 " +
	        "THEN 1 ELSE 0 END) AS correct_count, " +
	        "p.subject_code " +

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

	        "GROUP BY a.finished_at, p.subject_code " +

	        "ORDER BY a.finished_at ASC",

	    nativeQuery = true
	)
	List<Object[]> findLearningStatisticsBySubject(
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

	        "WITH ranked_results AS ( " +

	        "    SELECT " +
	        "        r.result_id, " +
	        "        p.subject_code, " +
	        "        r.unit_name, " +
	        "        r.is_correct, " +

	        "        DENSE_RANK() OVER ( " +
	        "            PARTITION BY " +
	        "                a.submission_id, " +
	        "                r.question_id " +
	        "            ORDER BY " +
	        "                a.finished_at ASC, " +
	        "                a.attempt_id ASC " +
	        "        ) AS rank_no " +

	        "    FROM problem_submission p " +

	        "    JOIN grading_attempt a " +
	        "    ON a.submission_id = p.submission_id " +

	        "    JOIN grading_result r " +
	        "    ON r.attempt_id = a.attempt_id " +

	        "    WHERE p.member_id = :memberId " +

	        "    AND a.status = 'SUCCESS' " +

	        "    AND a.finished_at IS NOT NULL " +

	        "    AND r.status = 'SUCCESS' " +

	        "    AND r.is_correct IS NOT NULL " +

	        ") " +

	        "SELECT " +

	        "    rr.subject_code, " +

	        "    rr.unit_name, " +

	        "    rr.is_correct, " +

	        "    w.wrong_note_id, " +

	        "    w.status, " +

	        "    w.retry_count " +

	        "FROM ranked_results rr " +

	        "LEFT JOIN wrong_note w " +

	        "ON w.grading_result_id = rr.result_id " +

	        "AND w.member_id = :memberId " +

	        "WHERE rr.rank_no = 1 " +

	        "AND rr.unit_name IS NOT NULL " +

	        "AND TRIM(rr.unit_name) <> '' " +

	        "ORDER BY rr.subject_code, " +

	        "rr.unit_name, rr.result_id",

	    nativeQuery = true
	)
	List<Object[]> findWeaknessStatistics(
	    @Param("memberId") Long memberId
	);
	
	// ========================================
	// 10. 회원별 풀이내역 조회
	// 최초 성공 채점 결과 기준
	// 날짜 / 출처 / 과목 / 플랜 / 검색 / 페이지
	// ========================================

	@Query(
	    value =
	        "SELECT " +
	        "    r.result_id, " +
	        "    a.attempt_id, " +
	        "    p.submission_id, " +
	        "    q.question_id, " +
	        "    q.question_no, " +
	        "    p.learning_type, " +
	        "    p.subject_code, " +
	        "    sub.name AS subject_name, " +
	        "    r.unit_name, " +
	        "    q.question_text, " +
	        "    r.is_correct, " +
	        "    p.study_id, " +
	        "    pl.plan_id, " +
	        "    pl.plan_type, " +
	        "    a.finished_at " +

	        "FROM grading_result r " +

	        "JOIN grading_attempt a " +
	        "ON r.attempt_id = a.attempt_id " +

	        "JOIN problem_submission p " +
	        "ON a.submission_id = p.submission_id " +

	        "JOIN submitted_question q " +
	        "ON r.question_id = q.question_id " +
	        "AND q.submission_id = p.submission_id " +

	        "LEFT JOIN subject sub " +
	        "ON p.subject_code = sub.subject_code " +

	        "LEFT JOIN study st " +
	        "ON p.study_id = st.study_id " +

	        "LEFT JOIN plan pl " +
	        "ON st.plan_id = pl.plan_id " +
	        "AND pl.member_id = p.member_id " +

	        "WHERE p.member_id = :memberId " +

	        "AND a.status = 'SUCCESS' " +
	        "AND r.status = 'SUCCESS' " +
	        "AND r.is_correct IS NOT NULL " +

	        "AND a.finished_at >= :startDateTime " +
	        "AND a.finished_at < :endDateTime " +

	        "AND (:learningType IS NULL " +
	        "OR p.learning_type = :learningType) " +

			"AND (:subjectCode IS NULL " +
			"OR (CASE " +
			"    WHEN p.subject_code = 'KOR' THEN 'KOREAN' " +
			"    WHEN p.subject_code = 'ENG' THEN 'ENGLISH' " +
			"    ELSE p.subject_code " +
			"END) = :subjectCode) " +

	        "AND (:planType IS NULL " +
	        "OR pl.plan_type = :planType) " +

	        "AND (:keyword IS NULL " +
	        "OR LOCATE(:keyword, q.question_text) > 0 " +
	        "OR LOCATE(:keyword, r.unit_name) > 0) " +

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

	        "ORDER BY a.finished_at DESC, " +
	        "a.attempt_id DESC, q.sort_no ASC, r.result_id ASC",

	    countQuery =
	        "SELECT COUNT(*) " +

	        "FROM grading_result r " +

	        "JOIN grading_attempt a " +
	        "ON r.attempt_id = a.attempt_id " +

	        "JOIN problem_submission p " +
	        "ON a.submission_id = p.submission_id " +

	        "JOIN submitted_question q " +
	        "ON r.question_id = q.question_id " +
	        "AND q.submission_id = p.submission_id " +

	        "LEFT JOIN study st " +
	        "ON p.study_id = st.study_id " +

	        "LEFT JOIN plan pl " +
	        "ON st.plan_id = pl.plan_id " +
	        "AND pl.member_id = p.member_id " +

	        "WHERE p.member_id = :memberId " +

	        "AND a.status = 'SUCCESS' " +
	        "AND r.status = 'SUCCESS' " +
	        "AND r.is_correct IS NOT NULL " +

	        "AND a.finished_at >= :startDateTime " +
	        "AND a.finished_at < :endDateTime " +

	        "AND (:learningType IS NULL " +
	        "OR p.learning_type = :learningType) " +

			"AND (:subjectCode IS NULL " +
			"OR (CASE " +
			"    WHEN p.subject_code = 'KOR' THEN 'KOREAN' " +
			"    WHEN p.subject_code = 'ENG' THEN 'ENGLISH' " +
			"    ELSE p.subject_code " +
			"END) = :subjectCode) " +

	        "AND (:planType IS NULL " +
	        "OR pl.plan_type = :planType) " +

	        "AND (:keyword IS NULL " +
	        "OR LOCATE(:keyword, q.question_text) > 0 " +
	        "OR LOCATE(:keyword, r.unit_name) > 0) " +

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

	        ") ",

	    nativeQuery = true
	)
	Page<Object[]> findSolutionHistory(
	    @Param("memberId") Long memberId,
	    @Param("startDateTime") LocalDateTime startDateTime,
	    @Param("endDateTime") LocalDateTime endDateTime,
	    @Param("learningType") String learningType,
	    @Param("subjectCode") String subjectCode,
	    @Param("planType") String planType,
	    @Param("keyword") String keyword,
	    Pageable pageable
	);
	
	// ========================================
	// 11. 과목별 약점 분석 조회
	// 최초 성공 채점 결과 및 오답 원인·해결 상태
	// ========================================

	@Query(
	    value =
	        "SELECT " +
	        "    r.result_id, " +
	        "    p.subject_code, " +
	        "    sub.name AS subject_name, " +
	        "    r.unit_name, " +
	        "    r.is_correct, " +
	        "    w.wrong_note_id, " +
	        "    w.status AS wrong_note_status, " +
	        "    w.reason_type, " +
	        "    w.retry_count " +

	        "FROM grading_result r " +

	        "JOIN grading_attempt a " +
	        "ON r.attempt_id = a.attempt_id " +

	        "JOIN problem_submission p " +
	        "ON a.submission_id = p.submission_id " +

	        "JOIN submitted_question q " +
	        "ON r.question_id = q.question_id " +
	        "AND q.submission_id = p.submission_id " +

			"LEFT JOIN subject sub " +
			"ON (CASE " +
			"    WHEN p.subject_code = 'KOR' THEN 'KOREAN' " +
			"    WHEN p.subject_code = 'ENG' THEN 'ENGLISH' " +
			"    ELSE p.subject_code " +
			"END) = sub.subject_code " +

	        "LEFT JOIN wrong_note w " +
	        "ON w.grading_result_id = r.result_id " +
	        "AND w.member_id = :memberId " +
	        "AND r.is_correct = 0 " +

	        "WHERE p.member_id = :memberId " +

	        "AND p.subject_code = :subjectCode " +

	        "AND a.status = 'SUCCESS' " +
	        "AND a.finished_at IS NOT NULL " +
	        "AND r.status = 'SUCCESS' " +
	        "AND r.is_correct IS NOT NULL " +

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

	        "ORDER BY r.unit_name ASC, r.result_id ASC",

	    nativeQuery = true
	)
	List<Object[]> findWeaknessAnalysis(
	    @Param("memberId") Long memberId,
	    @Param("subjectCode") String subjectCode
	);

}