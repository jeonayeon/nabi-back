package com.nabi.service.aiLog;

import java.util.Map;

public interface AiLogService {
	// 파이썬(LLM) 부르고 ai_call_log에 한 줄 저장
	// 응답은 postForObject처럼 그대로 돌려줌
	// memberId: 누가 썼는지 (자동 분석처럼 사람 없으면 null) / featureCode: feature_policy의 기능 코드
	Map<String, Object> post(Long memberId, String featureCode,
			String url, Object body) throws Exception;
}
