package com.nabi.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Consult;

public interface ConsultRepository extends JpaRepository<Consult, Long> {
	// 상담 번호 + 회원으로 찾기
	Optional<Consult> findByConsultIdAndMember_MemberId(Long consultId, Long memberId);
}
