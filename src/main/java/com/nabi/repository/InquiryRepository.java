package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Inquiry;

public interface InquiryRepository extends JpaRepository<Inquiry, Long> {
	// 문의 전체 목록
	Page<Inquiry> findByMember_MemberIdOrderByCreatedAtDesc(Long memberId, Pageable pageable);
	Page<Inquiry> findByMember_MemberIdAndStatusOrderByCreatedAtDesc(Long memberId, String status, Pageable pageable);
	// 문의 상세
	Optional<Inquiry> findByInquiryIdAndMember_MemberId(Long inquiryId, Long memberId);
	
	List<Inquiry> findTop3ByStatusOrderByCreatedAtDesc(String status);

	// 대시보드 처리 대기 건수
	long countByStatus(String status);
}
