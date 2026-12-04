package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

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

}