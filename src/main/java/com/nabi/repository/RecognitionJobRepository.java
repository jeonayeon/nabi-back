package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.RecognitionJob;

public interface RecognitionJobRepository extends JpaRepository<RecognitionJob, Long> {

    // 제출 ID를 기준으로 가장 최근 인식 작업 조회
    Optional<RecognitionJob>
        findTopBySubmissionIdOrderByJobIdDesc(Long submissionId);

    // 특정 상태의 인식 작업 목록 조회
    List<RecognitionJob>
        findByStatusOrderByCreatedAtAsc(String status);

    // 특정 제출의 전체 인식 작업 내역 조회
    List<RecognitionJob>
        findBySubmissionIdOrderByJobIdDesc(Long submissionId);

    // 특정 제출에 진행 중인 인식 작업이 존재하는지 확인
    boolean existsBySubmissionIdAndStatusIn(Long submissionId, List<String> statuses);

}