package com.nabi.service.plan;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 약점 제안 (정시): 채점 결과의 약점 단원으로 "약점 보완" 제안을 만든다
 * 구현: PlanWeakServiceImpl
 */
public interface PlanWeakService {

	String ORIGIN = "WEAK";

	/** 약점 제안 만들기를 시작한다. skip: 과목별로 빼는 단원 */
	CompletableFuture<List<Map<String, Object>>> start(Map<String, Object> body, Long memberId, String planType, Map<String, List<String>> skip);
}
