package com.nabi.controller.mymembership;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 무료회원과 유료회원 모두 서비스 이용 가능.
 * 회원 등급에 따른 접근 제한은 적용하지 않는다.
 * 크레딧 및 로그인 검사는 기존 로직에서 처리한다.
 */
@Configuration
public class PremiumWebConfig implements WebMvcConfigurer {
}