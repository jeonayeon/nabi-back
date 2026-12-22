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
	public void onAuthenticationSuccess(
	        HttpServletRequest request,
	        HttpServletResponse response,
	        Authentication authentication)
	        throws IOException, ServletException {

	    PrincipalDetails principalDetails =
	            (PrincipalDetails) authentication.getPrincipal();

	    // 탈퇴 및 비활성 회원 토큰 발급 차단
	    if (!"ACTIVE".equals(principalDetails.getMember().getStatus())
	            || principalDetails.getMember().getWithdrawnAt() != null) {

	        response.sendError(
	                HttpServletResponse.SC_UNAUTHORIZED,
	                "사용할 수 없는 회원 계정입니다.");
	        return;
	    }

	    JWTToken jwtToken = new JWTToken();

	    // 소셜 로그인 전용 임시 토큰 생성
	    String tempToken = jwtToken.makeTempToken(
	            principalDetails.getUsername(),
	            principalDetails.getMember().getMemberId());

	    ResponseCookie tempTokenCookie =
	            ResponseCookie.from("temp_token", tempToken)
	                    .httpOnly(true)
	                    .secure(true)
	                    .path("/")
	                    .sameSite("None")
	                    .maxAge(60)
	                    .build();

	    response.addHeader(
	            "Set-Cookie", tempTokenCookie.toString());

	    String targetUrl = UriComponentsBuilder
	            .fromUriString(reactUri)
	            .build()
	            .toString();

	    getRedirectStrategy().sendRedirect(
	            request, response, targetUrl);
	}

}
