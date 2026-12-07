package com.nabi.config.oauth;

import java.io.IOException;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import com.nabi.auth.PrincipalDetails;
import com.nabi.config.jwt.JWTProperties;
import com.nabi.config.jwt.JWTToken;



// 11. OAuth2SuccessHandler : 소셜 로그인 성공 시 JWT 쿠키 발급 + React로 리다이렉트
//                            즉, 일반 로그인의 JwtAuthenticationFilter가 하던 "로그인 성공 시 JWT 쿠키 발급" 역할을, 소셜 로그인 쪽에서 대신 담당하는 파일



@Component
public class OAuth2SuccessHandler extends SimpleUrlAuthenticationSuccessHandler {
	
	@Value("${react-login-success-uri}") // application.properties에서 React 주소 주입
	private String reactUri;
	
	
	
	@Override
	public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
										Authentication authentication) throws IOException, ServletException {
		
		// 1. 신분증에서 username 꺼내서 refreshToken만 제작
		PrincipalDetails principalDetails = (PrincipalDetails)authentication.getPrincipal();
		JWTToken jwtToken = new JWTToken();
		
		String refreshToken = jwtToken.makeRefreshToken(principalDetails.getUsername());
		
		
		
		// 2. 1분짜리 임시 refreshToken인 "temp_token"을 쿠키에 담기
		ResponseCookie tempTokenCookie = ResponseCookie.from("temp_token", refreshToken)
				.httpOnly(true)
				.secure(true)
				.path("/")
				.sameSite("None")
				.maxAge(60000) // 1분
				.build();
		
		response.addHeader("Set-Cookie", tempTokenCookie.toString());
		
		
		
		// 3. 쿠키 세팅 후 React 페이지로 리다이렉트
		String targetUrl = UriComponentsBuilder.fromUriString(reactUri).build().toString();
		getRedirectStrategy().sendRedirect(request, response, targetUrl); 
	}

}
