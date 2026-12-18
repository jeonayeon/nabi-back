package com.nabi;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.service.plan.PlanRoadmapService;
import com.nabi.service.plan.PlanRoadmapServiceImpl;

@SpringBootTest
class PlanRoadmapServiceTests {

	@Autowired
	private PlanRoadmapService service;

	// 읽기만: 회원 4의 1단계 카드 데이터(로드맵 · 지금 성적)를 찍는다
	@Test
	void goalInfo() throws Exception {
		ObjectMapper om = new ObjectMapper();
		System.out.println("[로드맵 목표 NAESIN] " + om.writerWithDefaultPrettyPrinter().writeValueAsString(service.goalInfo(4L, "NAESIN")));
		System.out.println("[로드맵 목표 JEONGSI] " + om.writeValueAsString(service.goalInfo(4L, "JEONGSI")));
	}

	// 수능 최저 글 → 과목별 안내
	@Test
	void subjectGoals() throws Exception {
		java.lang.reflect.Method m = PlanRoadmapServiceImpl.class.getDeclaredMethod("subjectGoals", String.class);
		m.setAccessible(true);
		assertEquals(Map.of("KOREAN", 1, "ENGLISH", 3, "MATH", 1), m.invoke(null, "국·수 중 1개 포함 1등급 2개 이상, 영어 3등급·한국사 4등급 이내"));
		assertEquals(Map.of("ENGLISH", 2), m.invoke(null, "국·수·탐 중 2개 합 5 이내, 영어 2등급"));
		assertEquals(Map.of("KOREAN", 2, "MATH", 2), m.invoke(null, "국어, 수학 각 2등급 이내"));
		assertEquals(Map.of(), m.invoke(null, "3개 영역 합 7 이내"));
	}
}
