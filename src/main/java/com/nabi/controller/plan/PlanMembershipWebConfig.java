package com.nabi.controller.plan;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 프리미엄 멤버십이 있어야 부를 수 있는 플래너 주소.
 * 막지 않는 것: week, month, isActive, past·pastPlan, end·endSummary, check, study/detail, study/memo
 * (팀원의 오늘의 학습 화면도 이 주소들을 부르고, 멤버십이 끝나도 진행 중 플랜은 보고 체크·끝내기를 할 수 있게)
 */
@Configuration
public class PlanMembershipWebConfig implements WebMvcConfigurer {

	private static final String[] PER_TYPE = {
			// 플랜 만들기
			"/make", "/make/**", "/fill", "/toc", "/interpret", "/ratio", "/needTime",
			"/plan", "/plan/days", "/draft", "/confirm",
			// 수정하기, 할 일 직접 추가
			"/modify/**", "/study/add",
			// 주간 점검
			"/weekCheck/**",
	};

	@Autowired
	private PlanMembershipInterceptor planMembershipInterceptor;

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		List<String> paths = new ArrayList<>();
		for (String type : new String[] { "/naesinPlaner", "/jeongsiPlaner" }) {
			for (String p : PER_TYPE) paths.add(type + p);
		}
		paths.add("/plan/study/**");   // 학습 제안: 개념 카드·예제 문제·묻기·채점
		registry.addInterceptor(planMembershipInterceptor).addPathPatterns(paths);
	}
}
