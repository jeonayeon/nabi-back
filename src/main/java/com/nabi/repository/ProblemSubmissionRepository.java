package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.ProblemSubmission;

import java.time.LocalDateTime;
import java.util.Optional;

import javax.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProblemSubmissionRepository extends JpaRepository<ProblemSubmission, Long> {
	// 제출 정보 조회 및 쓰기 잠금
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query(
	    "SELECT p FROM ProblemSubmission p " +
	    "WHERE p.submissionId = :submissionId"
	)
	Optional<ProblemSubmission> findByIdForUpdate(

	    @Param("submissionId")
	    Long submissionId

	);
	
	
	Long countByMember_MemberId(Long memberId);
	Long countByMember_MemberIdAndCreatedAtAfter(Long memberId, LocalDateTime since);
}


