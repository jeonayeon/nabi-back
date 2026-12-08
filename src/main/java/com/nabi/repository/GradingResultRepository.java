package com.nabi.repository;

import java.util.List;
import java.util.Optional;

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

}