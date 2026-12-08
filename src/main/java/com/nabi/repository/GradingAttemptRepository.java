package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.GradingAttempt;

public interface GradingAttemptRepository
        extends JpaRepository<GradingAttempt, Long> {

    // ========================================
    // 1. 제출 내 가장 최근 채점 시도 조회
    // ========================================

    Optional<GradingAttempt>
        findTopBySubmission_SubmissionIdOrderByAttemptIdDesc(
            Long submissionId
        );


    // ========================================
    // 2. 동일 채점 요청 존재 여부 조회
    // ========================================

    Optional<GradingAttempt>
        findTopBySubmission_SubmissionIdAndRequestKeyOrderByAttemptIdDesc(
            Long submissionId,
            String requestKey
        );


    // ========================================
    // 3. 채점 진행 중인 작업 존재 여부 확인
    // ========================================

    boolean existsBySubmission_SubmissionIdAndStatusIn(
        Long submissionId,
        List<String> statuses
    );


    // ========================================
    // 4. 최근 성공한 채점 시도 조회
    // ========================================

    Optional<GradingAttempt>
        findTopBySubmission_SubmissionIdAndStatusOrderByAttemptIdDesc(
            Long submissionId,
            String status
        );


    // ========================================
    // 5. 제출 ID와 채점 시도 ID를 통한 조회
    // ========================================

    Optional<GradingAttempt>
        findBySubmission_SubmissionIdAndAttemptId(
            Long submissionId,
            Long attemptId
        );

}