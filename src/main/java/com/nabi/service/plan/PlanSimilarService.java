package com.nabi.service.plan;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 유사 문제 제안 (정시): 오답 노트로 "유사 문제" 제안을 만든다
 * 구현: PlanSimilarServiceImpl
 */
public interface PlanSimilarService {

	String ORIGIN = "SIMILAR";

	/** 유사 문제 제안 만들기를 시작한다. skip: 과목별로 빼는 단원 */
	CompletableFuture<List<Map<String, Object>>> start(Map<String, Object> body, Long memberId, String planType, Map<String, List<String>> skip);

	/** 제안에 쓴 오답(원본 문제) 목록 */
	List<Map<String, Object>> sources(Object ids);
}
