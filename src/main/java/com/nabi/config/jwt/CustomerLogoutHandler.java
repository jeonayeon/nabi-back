package com.nabi.config.jwt;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.stereotype.Component;



// 7. CustomerLogoutHandler : 로그아웃 요청 시 쿠키를 만료시켜 브라우저가 삭제하게 만드는 함수
//							  (헤더 방식은 React atom에서 token을 삭제하면 되지만, 쿠키 방식은 HttpOnly라 JS 접근 불가하기 때문에, 서버에서 직접 만료시켜 줘야 함)



@Component
public class CustomerLogoutHandler implements LogoutHandler {

	@Override
	public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
		
		// 1. 빈 토큰 값 + maxAge(0)으로 쿠키 즉시 만료
		ResponseCookie refreshTokenCookie = ResponseCookie.from("refresh_token", "")  // 바뀐점 1
				.httpOnly(true) 
				.secure(true) 
				.path("/") 
				.sameSite("None") 
				.maxAge(0)  // 바뀐점 2
				.build();
		
		// 2. 만료된 쿠키를 응답 헤더에 담아서 보내기
		response.addHeader("Set-Cookie", refreshTokenCookie.toString());
	}
	
}
