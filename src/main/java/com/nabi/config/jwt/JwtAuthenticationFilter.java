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
	protected void successfulAuthentication(
	        HttpServletRequest request,
	        HttpServletResponse response,
	        FilterChain chain,
	        Authentication authResult)
	        throws IOException, ServletException {

	    response.setContentType("application/json; charset=utf-8");

	    PrincipalDetails principalDetails =
	            (PrincipalDetails) authResult.getPrincipal();

	    Member member = principalDetails.getMember();

	    // 탈퇴 회원 토큰 발급 차단
	    if ("UNACTIVE".equals(member.getStatus())
	            || member.getWithdrawnAt() != null) {

	        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
	        response.getWriter().write("{\"error\":\"withdrawn\"}");
	        return;
	    }

	    // 정지 등 비활성 회원 토큰 발급 차단
	    if (!"ACTIVE".equals(member.getStatus())) {
	        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
	        response.getWriter().write("{\"error\":\"inactive\"}");
	        return;
	    }

	    String username = principalDetails.getUsername();
	    Long memberId = member.getMemberId();

	    MembershipUserDto membershipUser =
	            memberService.membershipUser(memberId);

	    // 회원 고유 번호를 포함한 토큰 발급
	    String accessToken =
	            jwtToken.makeAccessToken(username, memberId);

	    String refreshToken =
	            jwtToken.makeRefreshToken(username, memberId);

	    response.addHeader(
	            JWTProperties.HEADER_STRING,
	            JWTProperties.TOKEN_PREFIX + accessToken);

	    ResponseCookie refreshTokenCookie =
	            ResponseCookie.from("refresh_token", refreshToken)
	                    .httpOnly(true)
	                    .secure(true)
	                    .path("/")
	                    .sameSite("None")
	                    .maxAge(JWTProperties.REFRESH_EXPIRATION_TIME / 1000L)
	                    .build();

	    response.addHeader(
	            "Set-Cookie", refreshTokenCookie.toString());

	    ObjectMapper objectMapper = new ObjectMapper();
	    objectMapper.registerModule(new JavaTimeModule());

	    Map<String, Object> result =
	            objectMapper.convertValue(member, Map.class);

	    // 비밀번호 응답 제외
	    result.remove("passwordHash");

	    result.put("membershipUser", membershipUser);

	    response.getWriter().write(
	            objectMapper.writeValueAsString(result));
	}
	
	
	
	// 이렇게 나누는 이유는? 보안 때문에
	// accessToken - 브라우저가 자동으로 전송하지 않고 react가 API 요청마다 직접 담아 보내므로, CSRF 공격 위험을 줄이기 위해
	// refreshToken - HttpOnly라 JS 접근이 안되므로, 토큰 탈취 위험을 줄이기 위해 (refreshToken은 만료 기간이 상대적으로 길기 때문에 더 보안에 신경써야 한다) 
	
}