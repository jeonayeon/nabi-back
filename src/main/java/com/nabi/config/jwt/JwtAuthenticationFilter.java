package com.nabi.config.jwt;

import java.io.IOException;
import java.util.Map;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.MembershipUserDto;
import com.nabi.entity.Member;
import com.nabi.service.auth.MemberService;



// 5. JwtAuthenticationFilter : Spring Security가 사용자가 입력한 비밀번호를 해시화해서 신분증에서 꺼낸 비밀번호가 같은지 비교하고,
//								로그인 성공 시, 팔찌(JWT)를 만들어서 헤더 혹은 쿠키에 담아 돌려주는 매표소



public class JwtAuthenticationFilter extends UsernamePasswordAuthenticationFilter {

	private JWTToken jwtToken = new JWTToken(); 
	
	// 추가
	private final MemberService memberService;
	
	
	// 생성자
	public JwtAuthenticationFilter(AuthenticationManager authenticationManager, MemberService memberService) {
		super(authenticationManager);
        this.memberService = memberService;

		setFilterProcessesUrl("/login"); // 로그인 요청을 받을 URL 지정
	}



	@Override
	protected void successfulAuthentication(HttpServletRequest request, HttpServletResponse response, FilterChain chain,
											Authentication authResult) throws IOException, ServletException {
		
		// 인코딩
		response.setContentType("application/json; charset=utf-8");
		
		
		// 1. 인증이 완료된 신분증에서 이름을 꺼내고, 팔찌 2개를 제작한다
		PrincipalDetails principalDetails = (PrincipalDetails)authResult.getPrincipal();
		String username = principalDetails.getUsername();
		
		String accessToken = jwtToken.makeAccessToken(username);
		String refreshToken = jwtToken.makeRefreshToken(username);
		

		// 2. 응답(response) = 헤더(access토큰과 refresh 토큰 쿠키)+바디(사용자 정보)를 react에 보낸다
		//   1) accessToken : 앞에 "Bearer "을 붙이고, 헤더에 "Authentication"라는 이름으로 access 토큰을 담아 보낸다
		response.addHeader(JWTProperties.HEADER_STRING, JWTProperties.TOKEN_PREFIX+accessToken);
		
		//   2) refreshToken : refresh 토큰 쿠키를 만들어서, 헤더에 "Set-Cookie"라는 이름으로 refresh 토큰 쿠키를 담아 보낸다
		ResponseCookie refreshTokenCookie = ResponseCookie.from("refresh_token", refreshToken)
															.httpOnly(true) // JS 접근 차단
															.secure(true) // https(보안연결) 환경에서만 네트워크를 통해 전송되도록 제한
															.path("/") // 이 쿠키가 브라우저에서 백엔드에 자동 전송될 때 어떤 URL(경로)에서 유효한지를 지정 - 모든 경로에서 자동 전송
															.sameSite("None") // 크로스 오리진(Cross-Origin) 환경에서도 쿠키 전송을 허용
															.maxAge(100*6*6*12) // 쿠키 유효시간 - 12시간
															.build();
		response.addHeader("Set-Cookie", refreshTokenCookie.toString());
		
		//   3) 사용자 정보를 Body에 담아 보낸다 (단, 비밀번호는 꼭 제거)
		Member member = principalDetails.getMember();
		MembershipUserDto membershipUser = memberService.membershipUser(member.getMemberId());
		
		
		//      이때, 탈퇴한 회원(status=="UNACTIVE")이면 토큰발급을 거부한다!
		if ("UNACTIVE".equals(member.getStatus())) {
		    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		    response.getWriter().write("{\"error\":\"withdrawn\"}");
		    return;
		}
		
		member.setPasswordHash("");

		
		// 추가
		ObjectMapper objectMapper = new ObjectMapper();
		objectMapper.registerModule(new JavaTimeModule());

		Map<String, Object> result = objectMapper.convertValue(member, Map.class);
		result.put("membershipUser", membershipUser);

	//	이런 형태 {
	//			  "memberId": 1,
	//			  "name": "홍길동",
	//			  "profileImg": "abc.jpg",
	//			  "role": "USER",
	//			  "loginId": "hong123",
	//
	//			  "membershipUser": {
	//			    "membershipUserId": 5,
	//			    "status": "ACTIVE",
	//			    "startAt": "2026-01-01T00:00:00",
	//			    "membershipPrice": 9900
	//			  }
	//			}
		
		
		
		response.getWriter().write(objectMapper.writeValueAsString(result));
		
	}
	
	
	
	// 이렇게 나누는 이유는? 보안 때문에
	// accessToken - 브라우저가 자동으로 전송하지 않고 react가 API 요청마다 직접 담아 보내므로, CSRF 공격 위험을 줄이기 위해
	// refreshToken - HttpOnly라 JS 접근이 안되므로, 토큰 탈취 위험을 줄이기 위해 (refreshToken은 만료 기간이 상대적으로 길기 때문에 더 보안에 신경써야 한다) 
	
}