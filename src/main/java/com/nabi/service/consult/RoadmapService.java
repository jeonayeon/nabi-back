package com.nabi.service.consult;

import java.util.List;
import java.util.Map;

public interface RoadmapService {
	// 새로 만들기
	List<Map<String, Object>> pickList(Long memberId, String type) throws Exception;
	// 버전 목록
	List<Map<String, Object>> versionList(Long memberId, String type) throws Exception;
	// 로드맵 하나
	Map<String, Object> roadmapDetail(Long memberId, String type, Long roadmapId) throws Exception;
	// 로드맵 만들기 - 고른 상담 요약으로
	Map<String, Object> makeRoadmap(Long memberId, String type, List<Long> consultIds) throws Exception;
}
