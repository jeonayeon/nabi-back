package com.nabi.controller.plan;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class PlanMembershipWebConfig implements WebMvcConfigurer {

	// 플랜 만들기에서 AI를 부르는 주소: 저장할 크레딧이 있어야 한다 (/confirm은 저장하면서 직접 확인한다)
	private static final String[] MAKE_AI = {
			"/fill", "/toc", "/interpret", "/ratio", "/needTime", "/plan", "/plan/days", "/draft",
	};

	@Autowired
	private PlanCreditInterceptor planCreditInterceptor;

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		List<String> makeAi = new ArrayList<>();
		for (String type : new String[] { "/naesinPlaner", "/jeongsiPlaner" }) {
			for (String p : MAKE_AI) makeAi.add(type + p);
		}
		registry.addInterceptor(planCreditInterceptor).addPathPatterns(makeAi);
	}
}
