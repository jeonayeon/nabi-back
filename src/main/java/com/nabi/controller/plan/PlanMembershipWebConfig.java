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

	// 플랜 만들기에서 AI를 부르는 주소: 저장할 크레딧이 있어야 한다 (/confirm은 저장하면서 직접 확인한다)
	private static final String[] MAKE_AI = {
			"/fill", "/toc", "/interpret", "/ratio", "/needTime", "/plan", "/plan/days", "/draft",
	};

	@Autowired
	private PlanMembershipInterceptor planMembershipInterceptor;

	@Autowired
	private PlanCreditInterceptor planCreditInterceptor;

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		List<String> paths = new ArrayList<>();
		List<String> makeAi = new ArrayList<>();
		for (String type : new String[] { "/naesinPlaner", "/jeongsiPlaner" }) {
			for (String p : PER_TYPE) paths.add(type + p);
			for (String p : MAKE_AI) makeAi.add(type + p);
		}
		paths.add("/plan/study/**");   // 학습 제안: 개념 카드·예제 문제·묻기·채점
		registry.addInterceptor(planMembershipInterceptor).addPathPatterns(paths);
		registry.addInterceptor(planCreditInterceptor).addPathPatterns(makeAi);   // 멤버십 확인 다음
	}
}
