package com.nabi.repository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.entity.SubmittedQuestion;

public interface SubmittedQuestionRepository extends JpaRepository<SubmittedQuestion, Long> {

    // 제출 ID를 기준으로 전체 문항 순서대로 조회
    List<SubmittedQuestion> findBySubmission_SubmissionIdOrderBySortNoAsc(Long submissionId);

    // 제출 ID와 문항 ID를 기준으로 특정 문항 조회
    Optional<SubmittedQuestion> findBySubmission_SubmissionIdAndQuestionId(Long submissionId, Long questionId);

    // 특정 제출의 전체 문항 수 조회
    long countBySubmission_SubmissionId(Long submissionId);

    // AI 인식 확인이 필요한 문항 수 조회
    long countBySubmission_SubmissionIdAndNeedsReviewTrue(Long submissionId);

    // 사용자가 아직 확인하지 않은 문항 수 조회
    long countBySubmission_SubmissionIdAndReviewedAtIsNull(Long submissionId);

    // 특정 제출에 문항 데이터가 존재하는지 확인
    boolean existsBySubmission_SubmissionId(Long submissionId);
    
	 // ========================================
	 // 개별 문항 재검사 시작
	 // ========================================
	
	 @Modifying(
	     clearAutomatically = true,
	     flushAutomatically = true
	 )
	 @Query(
	     value =
	         "UPDATE submitted_question " +
	
	         "SET recognition_retry_count = " +
	         "recognition_retry_count + 1, " +
	
	         "recognition_retry_in_progress = TRUE, " +
	
	         "recognition_retry_started_at = :startedAt, " +
	
	         "updated_at = :startedAt " +
	
	         "WHERE question_id = :questionId " +
	
	         "AND submission_id = :submissionId " +
	
	         "AND recognition_retry_count < 3 " +
	
	         "AND recognition_retry_in_progress = FALSE " +
	
	         "AND needs_review = TRUE " +
	
	         "AND reviewed_at IS NULL " +
	
	         "AND file_id IS NOT NULL " +
	
	         "AND question_type <> 'GROUP'",
	
	     nativeQuery = true
	 )
	 int startRecognitionRetry(
	
	     @Param("submissionId")
	     Long submissionId,
	
	     @Param("questionId")
	     Long questionId,
	
	     @Param("startedAt")
	     LocalDateTime startedAt
	 );
	 
	// ========================================
	// 개별 문항 재검사 종료
	// ========================================

	@Modifying(
	    clearAutomatically = true,
	    flushAutomatically = true
	)
	@Query(
	    value =
	        "UPDATE submitted_question " +

	        "SET recognition_retry_in_progress = FALSE, " +

	        "updated_at = CURRENT_TIMESTAMP(6) " +

	        "WHERE question_id = :questionId " +

	        "AND submission_id = :submissionId " +

	        "AND recognition_retry_in_progress = TRUE " +

	        "AND recognition_retry_started_at = :startedAt",

	    nativeQuery = true
	)
	int finishRecognitionRetry(

	    @Param("submissionId")
	    Long submissionId,

	    @Param("questionId")
	    Long questionId,

	    @Param("startedAt")
	    LocalDateTime startedAt
	);
	
	// ========================================
	// 제출 내 재검사 진행 중인 문항 존재 여부
	// ========================================

	boolean existsBySubmission_SubmissionIdAndRecognitionRetryInProgressTrue(

	    Long submissionId

	);

}