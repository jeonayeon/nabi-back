package com.nabi.service.plan;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import com.nabi.entity.Roadmap;

/**
 * 로드맵 목표 반영: 만들기 1단계 "입시 로드맵 목표 반영" 카드의 데이터와, 확정 때 저장할 목표 값
 * 구현: PlanRoadmapServiceImpl
 */
public interface PlanRoadmapService {

	/** 확정 때 저장할 목표 값 */
	class Goal {
		Roadmap roadmap;                                    // 내 지금 로드맵일 때만
		BigDecimal gradeTarget;                             // 내신 평균 등급(1~9) 또는 백분위(0~100)
		Map<String, BigDecimal> subjects = new LinkedHashMap<>();   // 과목별 목표 등급(1~9)
	}

	/**
	 * 1단계 카드 데이터 (planType: NAESIN → 수시 로드맵, JEONGSI → 정시 로드맵)
	 * { hasRoadmap, roadmapId, goalKind, baseIdx, targets, now }
	 */
	Map<String, Object> goalInfo(Long memberId, String planType) throws Exception;

	/** 확정 요청의 roadmapGoal을 검사해 저장할 값으로. 로드맵 반영을 끈 플랜이면 null */
	Goal goalOf(Map<String, Object> req, Long memberId, String planType);
}
