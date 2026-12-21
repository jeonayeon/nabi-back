package com.nabi.controller.mymembership;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * PremiumInterceptor(문지기)를 "어느 주소 앞에 세울지" 정하는 설정.
 *
 * 막는 것
 *   - /jokbo/trend : 족보 출제 경향
 *   - /consult/**  : 입시 컨설팅 전부 (상담 시작·채팅·리포트·로드맵·통계 등)
 * 막지 않는 것
 *   - /consult/result/** : 합격자 등록 화면 (등록·목록·캡처 보기·수정·삭제)
 *
 * 막을 주소를 늘리거나 줄이고 싶으면 아래 addPathPatterns / excludePathPatterns 에 주소만 추가·삭제하면 된다.
 * 플래너용 PlanMembershipWebConfig 와는 따로 등록되고, 막는 주소가 겹치지 않아 서로 영향이 없다.
 */
@Configuration   // 서버가 켜질 때 스프링이 이 설정을 읽어서 적용한다
public class PremiumWebConfig implements WebMvcConfigurer {

	// 실제로 막는 일을 하는 인터셉터
	@Autowired
	private PremiumInterceptor premiumInterceptor;

	// 인터셉터를 등록하는 곳
	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(premiumInterceptor)
				// addPathPatterns: 이 주소들로 오는 요청에 문지기를 세운다
				//   /** = 그 아래 모든 주소 (예: /consult/chat/3, /consult/roadmap/make ...)
				.addPathPatterns(
						"/jokbo/trend",          // 족보 출제 경향
						"/consult/**")           // 입시 컨설팅 전부
				// excludePathPatterns: 위에서 막은 주소 중에서 "예외로 열어둘" 주소
				//   /consult/** 에 포함되지만 여기 적힌 주소는 멤버십 없이도 통과한다
				.excludePathPatterns(
						"/consult/result/**");   // 합격자 등록·목록·캡처·수정·삭제
	}
}
