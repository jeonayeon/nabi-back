package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.ConsultMessage;

public interface ConsultMessageRepository extends JpaRepository<ConsultMessage, Long> {
	// AI 답변 있는지
	boolean existsByConsult_ConsultIdAndRole(Long consultId, String role);
	// 역할별 첫 메시지 - 첫 질문(USER), 첫 답변(ASSISTANT)
	Optional<ConsultMessage> findFirstByConsult_ConsultIdAndRoleOrderByTurnNoAsc(Long consultId, String role);
	// 상담의 메세지 전부 - 턴 순서, 같은 턴은 저장 순서(질문, 답변)
	List<ConsultMessage> findByConsult_ConsultIdOrderByTurnNoAscMessageIdAsc(Long consultId);
	// 마지막 메세지 - 다음 턴 번호 구하기
	Optional<ConsultMessage> findTopByConsult_ConsultIdOrderByTurnNoDesc(Long consultId);
}
