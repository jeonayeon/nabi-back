package com.nabi.service.consult;

import java.util.Map;

public interface ConsultSetupService {
	// 상담 설정 화면 - 목표, 내신, 모의고사, 학생부 한 번에 가져오기
	Map<String, Object> getSetup(Long memberId) throws Exception;
	// 상담 시작 - consult + summary 스냅샷 + 첫 질문 저장, consultId 돌려줌
	Long startConsult(Long memberId, Map<String, Object> body) throws Exception;
}
