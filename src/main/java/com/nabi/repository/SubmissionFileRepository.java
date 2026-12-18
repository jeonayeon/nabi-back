package com.nabi.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.entity.SubmissionFile;

public interface SubmissionFileRepository extends JpaRepository<SubmissionFile, Long> {

    // 제출 ID를 기준으로 첨부 파일 목록을 업로드 순서대로 조회
    List<SubmissionFile> findBySubmission_SubmissionIdOrderBySortNoAsc(Long submissionId);

    // 제출 ID와 파일 ID를 기준으로 특정 파일 조회
    Optional<SubmissionFile> findBySubmission_SubmissionIdAndFileId(Long submissionId, Long fileId);

    // 특정 제출의 첨부 파일 개수 조회
    long countBySubmission_SubmissionId(Long submissionId);


    // ========================================
    // 월 업로드 페이지 사용량 집계
    // ========================================

    @Query(
        "SELECT COALESCE(SUM(f.pageCount), 0) " +
        "FROM SubmissionFile f " +
        "WHERE f.member.memberId = :memberId " +
        "AND f.createdAt >= :periodStart " +
        "AND f.createdAt < :periodEnd"
    )
    Long sumUploadPages(
            @Param("memberId") Long memberId,
            @Param("periodStart") LocalDateTime periodStart,
            @Param("periodEnd") LocalDateTime periodEnd);


    // ========================================
    // 페이지 수 미확인 파일 개수 조회
    // ========================================

    long countByMember_MemberIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThanAndPageCountIsNull(
            Long memberId,
            LocalDateTime periodStart,
            LocalDateTime periodEnd);

}