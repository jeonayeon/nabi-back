package com.nabi.service.consult;

import java.util.List;
import java.util.Map;

public interface RoadmapService {
	// 새로 만들기 팝업 - 고를 수 있는 상담 목록 (type: SUSI / JEONGSI)
	List<Map<String, Object>> pickList(Long memberId, String type) throws Exception;
	// 버전 목록 - 버전 선택 드롭다운
	List<Map<String, Object>> versionList(Long memberId, String type) throws Exception;
	// 로드맵 하나 - roadmapId가 null이면 지금 버전
	Map<String, Object> roadmapDetail(Long memberId, String type, Long roadmapId) throws Exception;
	// 로드맵 만들기 - 고른 상담 요약으로 (기준 학교 하나만 할 일 만듦)
	Map<String, Object> makeRoadmap(Long memberId, String type, List<Long> consultIds) throws Exception;
	// 목표 학교 하나의 학기별 할 일 - 있으면 저장된 것, 없으면 만들어서 저장
	List<Object> roadmapPlan(Long memberId, Long roadmapId, int idx) throws Exception;
}