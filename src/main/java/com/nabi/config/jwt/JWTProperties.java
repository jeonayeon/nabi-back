package com.nabi.config.jwt;



// 3. JWTProperties : 토큰 관련 설명서 (팔찌가 어떻게 생겼는지 - 유효시간, 서명키, 헤더 형식)



public interface JWTProperties {
	
	String SECRET = "nabinabinabi"; // 토큰 위조 방지 서명키
	Integer ACCESS_EXPIRATION_TIME = 1000*60*60*24; // accessToken 만료시간   나중에 1000*60*10으로 바꾸기
	Integer REFRESH_EXPIRATION_TIME = 1000*60*60*24*2; // refreshToken 만료시간
	String TOKEN_PREFIX = "Bearer "; // 토큰 앞에 붙는 타입 표시 (공백 포함)
	String HEADER_STRING = "Authorization"; // 토큰을 담는 HTTP 헤더 이름 
	
}
