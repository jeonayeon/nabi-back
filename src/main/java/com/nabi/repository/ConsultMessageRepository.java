package com.nabi.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.ConsultMessage;

public interface ConsultMessageRepository extends JpaRepository<ConsultMessage, Long> {
	// AI 답변 있는지
	boolean existsByConsult_ConsultIdAndRole(Long consultId, String role);
	// 역할별 첫 메시지 - 첫 질문(USER), 첫 답변(ASSISTANT)
	Optional<ConsultMessage> findFirstByConsult_ConsultIdAndRoleOrderByTurnNoAsc(Long consultId, String role);
}
