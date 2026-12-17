package com.nabi.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Consult;

public interface ConsultRepository extends JpaRepository<Consult, Long> {
	// 상담 번호 + 회원으로 찾기
	Optional<Consult> findByConsultIdAndMember_MemberId(Long consultId, Long memberId);
	// 내 상담 목록
	List<Consult> findByMember_MemberIdOrderByCreatedAtDesc(Long memberId);
	// 상담 목록 - 수시/정시
	List<Consult> findByMember_MemberIdAndTypeOrderByCreatedAtDesc(Long memberId, String type);

	
	Long countByMember_MemberId(Long memberId);
	Long countByMember_MemberIdAndCreatedAtAfter(Long memberId, LocalDateTime since);
}
