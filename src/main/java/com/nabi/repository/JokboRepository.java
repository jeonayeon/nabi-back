package com.nabi.repository;

import java.time.LocalDateTime;
import java.util.List;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Jokbo;



public interface JokboRepository extends JpaRepository<Jokbo, Long> {
	
	List<Jokbo> findBySchool_SchoolId(Long schoolId) throws Exception;

	// 내가 올린 족보 - 작성 중(DRAFT) 제외
	Page<Jokbo> findByMember_MemberIdAndStatusNotOrderByCreatedAtDesc(Long memberId, String status, Pageable pageable);
	// 내 작성 중 족보들 - 남은 것 정리용
	List<Jokbo> findByMember_MemberIdAndStatus(Long memberId, String status);

	// 자동 경향 분석 - 승인된 족보 전체
	List<Jokbo> findByStatus(String status);

	List<Jokbo> findTop3ByStatusOrderByCreatedAtDesc(String status);

	// 대시보드 처리 대기 건수
	long countByStatus(String status);

	Long countByMember_MemberId(Long memberId);
	Long countByMember_MemberIdAndCreatedAtAfter(Long memberId, LocalDateTime since);

}
