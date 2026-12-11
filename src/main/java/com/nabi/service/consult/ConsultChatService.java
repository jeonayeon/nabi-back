package com.nabi.service.consult;

import java.util.Map;

public interface ConsultChatService {
	// 첫 상담 답변 - 표 + 요약, 이미 있으면 저장된 거 반환
	Map<String, Object> makeReport(Long memberId, Long consultId) throws Exception;
}
