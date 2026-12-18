package com.nabi.service.plan;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 족보 제안: 고른 족보에서 자주 나온 단원으로 "족보 연계" 제안을 만든다
 * 구현: PlanJokboServiceImpl
 */
public interface PlanJokboService {

	String SUBJECT = "MATH";                    // 지금은 수학만 반영한다 (화면 문구와 같게)

	/** 만든 결과. info: 초안 화면에 보여 줄 반영 결과 { status, total, exams }. 족보를 쓰지 않는 플랜이면 null */
	class Made {
		final List<Map<String, Object>> rows;
		final Map<String, Object> info;

		Made(List<Map<String, Object>> rows, Map<String, Object> info) {
			this.rows = rows;
			this.info = info;
		}
	}

	/** 만들기 1단계: 고를 수 있는 족보 목록 */
	List<Map<String, Object>> choices(Long memberId);

	/** 족보 제안 만들기를 시작한다. 반영할 족보가 없거나 실패하면 rows가 빈 목록이다 */
	CompletableFuture<Made> start(Map<String, Object> body, Long memberId, String planType, List<String> skipTopics);
}
