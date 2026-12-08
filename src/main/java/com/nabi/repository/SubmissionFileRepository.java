package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.SubmissionFile;

public interface SubmissionFileRepository extends JpaRepository<SubmissionFile, Long> {

    // 제출 ID를 기준으로 첨부 파일 목록을 업로드 순서대로 조회
    List<SubmissionFile> findBySubmission_SubmissionIdOrderBySortNoAsc(Long submissionId);

    // 제출 ID와 파일 ID를 기준으로 특정 파일 조회
    Optional<SubmissionFile> findBySubmission_SubmissionIdAndFileId(Long submissionId, Long fileId);

    // 특정 제출의 첨부 파일 개수 조회
    long countBySubmission_SubmissionId(Long submissionId);

}