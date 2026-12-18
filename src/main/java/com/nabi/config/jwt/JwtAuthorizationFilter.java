package com.nabi.config.jwt;

import java.io.IOException;
import java.util.Optional;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.TokenExpiredException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.nabi.auth.PrincipalDetails;
import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;
import com.nabi.service.auth.MemberService;




// 6. JwtAuthorizationFilter : 로그인이 완료된 상태에서 이후 어떤 요청을 보낼 때마다,
//							   accessToken을 검사하고 통과/거절한다



public class JwtAuthorizationFilter extends BasicAuthenticationFilter {

	private MemberRepository memberRepository;

	private MemberService memberService;
	
	// 1. 생성자
	public JwtAuthorizationFilter(AuthenticationManager authenticationManager, MemberRepository memberRepository, MemberService memberService) {
		super(authenticationManager);
		this.memberRepository = memberRepository;
		this.memberService = memberService;  
	}
	
	
	
	// 2. ""로 시작하는 요청만 빼고 이 필터를 거치도록 설정 (해당 요청들은 그냥 통과)
	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) throws ServletException {
		
		String uri = request.getRequestURI();
		return uri.equals("/")
			 || uri.startsWith("/login")
			 || uri.startsWith("/join")
			 || uri.startsWith("/social")
			 || uri.startsWith("/image"); // <img> 태그는 axios 인터셉터를 안 거치기 때문에 Authorization 헤더를 실을 방법이 없어서 로그인 여부와 상관없이 그냥 통과시켜야 헤더에 프로필 사진이 제대로 뜸
	}

	
	
	// 3. Cookie 목록에서 원하는 이름의 토큰값만 꺼내는 헬퍼
	private String resolveTokenFromCookie(HttpServletRequest request, String token) {
		
		if (request.getCookies() == null) return null;
		
		for (Cookie cookie : request.getCookies()) {
			if (token.equals(cookie.getName())) return cookie.getValue();
		}
		return null;
	}

	
	
	// 4. refreshToken으로 accessToken을 재발급하고 refreshToken도 재발급받아서 헤더에 담는 함수 - 2번 쓰니까 따로 뺐음
	private void createAllToken(HttpServletResponse response, String username) {
		
		JWTToken jwtToken = new JWTToken();
		
		String nAccessToken = jwtToken.makeAccessToken(username);
		String nRefreshToken = jwtToken.makeRefreshToken(username);
		
		response.addHeader(JWTProperties.HEADER_STRING, JWTProperties.TOKEN_PREFIX + nAccessToken);
		
		ResponseCookie refreshTokenCookie = ResponseCookie.from("refresh_token", nRefreshToken)
														  .httpOnly(true)
														  .secure(true)
														  .path("/")
														  .sameSite("None")
														  .maxAge(3600*24*7) // 7일 (refresh로는 적당)
														  .build();
		
		response.addHeader("Set-Cookie", refreshTokenCookie.toString());
	}
	
	
	
	// 4. 요청(request)이 들어오면, 
	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
												throws IOException, ServletException {
		
		
		if (request.getRequestURI().contains("/auth/social")) {
			createSocialToken(request, response);
			return;
		}
		
		// 1. 헤더에서 accessToken 꺼내기
		String header = request.getHeader(JWTProperties.HEADER_STRING);
		String accessToken = (header != null && header.startsWith(JWTProperties.TOKEN_PREFIX)) // 
							 ? header.replace(JWTProperties.TOKEN_PREFIX, "") // "Bearer "만 지우면 됨
							 : null;
		
		// 만약 accessToken이 없다면, "/"(랜딩페이지)는 접근할 수 있지만 나머지는 "로그인 필요" 에러가 나도록
		if (accessToken == null) {
			response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "로그인 필요");
			return;
		}
		
		
		
		
		try {
			// Case 1. accessToken 정상 -----------------------------------------------------------------
			//   1) JWT 토큰에서 username을 꺼내고, (이때, secret 키로 accessToken을 먼저 검증한 뒤 안전하게 꺼냄)
			String username = JWT.require(Algorithm.HMAC512(JWTProperties.SECRET))
								 .build()
								 .verify(accessToken)
								 .getClaim("sub")
								 .asString();
			
			if (username == null || username.isEmpty()) {
				response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "로그인 필요");
				return;
			}
			
			
			//   2) 그 username으로 DB에서 사용자 정보를 조회하고, 
			Optional<Member> ouser = memberRepository.findByLoginId(username);
			if (ouser.isEmpty()) {
				response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "사용자 오류");
				return;
			}
			
			
			//   3) SecurityContext에 신분증과 역할들을 저장한 후 통과시킨다
			PrincipalDetails principalDetails = new PrincipalDetails(ouser.get());
			UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(principalDetails, null, principalDetails.getAuthorities()); 
			
			SecurityContextHolder.getContext().setAuthentication(auth);
			chain.doFilter(request, response);
		
		} catch (TokenExpiredException e) {
			e.printStackTrace();
			
			// Case 2. accessToken 만료, refreshToken 정상 --------------------------------------------------------------------
			//   1) 쿠키에서 refreshToken을 꺼내고,
			String refreshToken = resolveTokenFromCookie(request, "refresh_token");
			if (refreshToken == null) {
				response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "사용자 오류");
				return;
			}
			
			try {
				//   2) 그 refreshToken에서 다시 username을 꺼내고, 
				String username = JWT.require(Algorithm.HMAC512(JWTProperties.SECRET))
								 	 .build()
								 	 .verify(refreshToken)
								 	 .getClaim("sub")
								 	 .asString();
				
				if (username == null || username.isEmpty()) {
					response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "사용자 오류");
					return;
				}
				
				//   3) 그 username으로 DB에서 사용자 정보를 조회하고,
				Optional<Member> ouser = memberRepository.findByLoginId(username);
				if (ouser.isEmpty()) {
					response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "사용자 오류");
					return;
				}
				
				//   4) refreshToken으로 accessToken을 재발급하고 refreshToken도 재발급받아서 헤더에 담고, 
				createAllToken(response, username);

				//   5) SecurityContext에 신분증과 역할들을 저장한 후 통과시킨다
				PrincipalDetails principalDetails = new PrincipalDetails(ouser.get());
				UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(principalDetails, null, principalDetails.getAuthorities()); 
				
				SecurityContextHolder.getContext().setAuthentication(auth);
				chain.doFilter(request, response);
			
			} catch (TokenExpiredException e2) {
				e2.printStackTrace();
				
				// Case 3. refreshToken 만료 -----------------------------------------------------------------------------------
				response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "로그인 필요");
			}
		}
	}
		
		// 소셜로그인만 특별히 예외로, 
		private void createSocialToken(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
			
			response.setContentType("application/json; charset=UTF-8"); // 인코딩
			
			String tempToken = resolveTokenFromCookie(request, "temp_token");
			
			try {
				String username = JWT.require(Algorithm.HMAC512(JWTProperties.SECRET))
						.build()
						.verify(tempToken)
						.getClaim("sub")
						.asString();
				
				if(username==null || username.isEmpty()) {
					response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "사용자 정보 오류");
					return;
				}
				
				Optional<Member> omember = memberRepository.findByLoginId(username);
				
				if(omember.isEmpty()) {
					response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "사용자 정보 오류");
					return;
				}
				
				Member member = omember.get();
				
				//   이때, 탈퇴한 회원(status=="UNACTIVE")이면 토큰 발급을 거부한다!
				if ("UNACTIVE".equals(member.getStatus())) {
					response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
					response.getWriter().write("{\"error\":\"withdrawn\"}");
					return;
				}
				
				// temp_token도 무효화
				ResponseCookie tempTokenCookie = ResponseCookie.from("temp_token", "")
						.httpOnly(true)
						.secure(true)
						.path("/")
						.sameSite("None")
						.maxAge(0)
						.build();
				
				response.setHeader("Set-Cookie", tempTokenCookie.toString());
				
				createAllToken(response, username);
			
				// 비밀번호 리셋
				member.setPasswordHash("");
				
			    // 사용자 정보 바디에 담아서 보냄
				ObjectMapper objectMapper = new ObjectMapper();
				objectMapper.registerModule(new JavaTimeModule());
				response.getWriter().write(objectMapper.writeValueAsString(member));
				
			} catch (TokenExpiredException e) {
				e.printStackTrace();
				response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "만료시간 오류");
			}
		}
	}