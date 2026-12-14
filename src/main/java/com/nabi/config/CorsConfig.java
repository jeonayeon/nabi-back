package com.nabi.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import com.nabi.config.jwt.JWTProperties;

@Configuration
public class CorsConfig {

	@Bean
	public CorsFilter corsFilter() {
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowCredentials(true); // 프론트의 Access-Control-Allow-Credentials 요청에 대한 허용
		config.addAllowedOrigin("http://localhost:5173");
//		config.addAllowedOriginPattern("*");
		config.addAllowedHeader("*");
		config.addAllowedMethod("*");
		config.addExposedHeader(JWTProperties.HEADER_STRING); //react 에서 토큰을 헤더로 받기 위해 반드시 필요
		config.addExposedHeader("Content-Disposition"); // 다운로드 파일 이름을 화면에서 읽을 수 있게
//		source.registerCorsConfiguration("/*", config);
//		source.registerCorsConfiguration("/*/*", config);
		source.registerCorsConfiguration("/**", config);
	
		return new CorsFilter(source);
	}
}
