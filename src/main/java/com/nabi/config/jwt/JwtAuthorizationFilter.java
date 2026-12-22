package com.nabi.config.jwt;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;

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
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.exceptions.TokenExpiredException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.nabi.auth.PrincipalDetails;
import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;
import com.nabi.service.auth.MemberService;

public class JwtAuthorizationFilter extends BasicAuthenticationFilter {

    private final MemberRepository memberRepository;
    private final MemberService memberService;

    public JwtAuthorizationFilter(
            AuthenticationManager authenticationManager,
            MemberRepository memberRepository,
            MemberService memberService) {

        super(authenticationManager);
        this.memberRepository = memberRepository;
        this.memberService = memberService;
    }

    // 인증 제외 경로
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request)
            throws ServletException {

        String uri = request.getRequestURI();

        return uri.equals("/")
                || uri.startsWith("/login")
                || uri.startsWith("/join")
                || uri.startsWith("/social")
                || uri.startsWith("/image");
    }

    // 쿠키에서 토큰 조회
    private String resolveTokenFromCookie(
            HttpServletRequest request, String token) {

        if (request.getCookies() == null) {
            return null;
        }

        for (Cookie cookie : request.getCookies()) {
            if (token.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }

        return null;
    }

    // 토큰 서명, 만료시간 및 타입 검증
    private DecodedJWT verifyToken(
            String token, String tokenType) {

        if (token == null || token.isBlank()) {
            throw new JWTVerificationException("토큰이 없습니다.");
        }

        return JWT.require(
                    Algorithm.HMAC512(JWTProperties.SECRET))
                .withClaim("tokenType", tokenType)
                .build()
                .verify(token);
    }

    // 회원 고유 번호 기준 조회 및 상태 검증
    private Member resolveMember(DecodedJWT token) {

        Long memberId = token.getClaim("memberId").asLong();
        String username = token.getSubject();

        if (memberId == null
                || username == null
                || username.isBlank()) {

            throw new JWTVerificationException(
                    "회원 인증 정보가 없습니다.");
        }

        Member member = memberRepository.findById(memberId)
                .orElseThrow(() ->
                        new JWTVerificationException(
                                "회원 정보가 없습니다."));

        if (!Objects.equals(username, member.getLoginId())) {
            throw new JWTVerificationException(
                    "회원 정보가 일치하지 않습니다.");
        }

        if (!"ACTIVE".equals(member.getStatus())
                || member.getWithdrawnAt() != null) {

            throw new JWTVerificationException(
                    "사용할 수 없는 회원 계정입니다.");
        }

        return member;
    }

    // 인증 정보 등록
    private void authenticate(Member member) {

        PrincipalDetails principalDetails =
                new PrincipalDetails(member);

        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(
                        principalDetails,
                        null,
                        principalDetails.getAuthorities());

        SecurityContextHolder.getContext()
                .setAuthentication(auth);
    }

    // Access 및 Refresh 토큰 재발급
    private void createAllToken(
            HttpServletResponse response, Member member) {

        JWTToken jwtToken = new JWTToken();

        String accessToken = jwtToken.makeAccessToken(
                member.getLoginId(),
                member.getMemberId());

        String refreshToken = jwtToken.makeRefreshToken(
                member.getLoginId(),
                member.getMemberId());

        response.addHeader(
                JWTProperties.HEADER_STRING,
                JWTProperties.TOKEN_PREFIX + accessToken);

        ResponseCookie refreshTokenCookie =
                ResponseCookie.from("refresh_token", refreshToken)
                        .httpOnly(true)
                        .secure(true)
                        .path("/")
                        .sameSite("None")
                        .maxAge(
                            JWTProperties.REFRESH_EXPIRATION_TIME
                            / 1000L)
                        .build();

        response.addHeader(
                "Set-Cookie", refreshTokenCookie.toString());
    }

    // 인증 실패 응답
    private void unauthorized(HttpServletResponse response)
            throws IOException {

        SecurityContextHolder.clearContext();

        response.sendError(
                HttpServletResponse.SC_UNAUTHORIZED,
                "로그인이 필요하거나 인증 정보가 만료되었습니다.");
    }

    // 요청별 JWT 인증
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain)
            throws IOException, ServletException {

        // 소셜 로그인 임시 토큰 처리
        if (request.getRequestURI().contains("/auth/social")) {
            createSocialToken(request, response);
            return;
        }

        String header =
                request.getHeader(JWTProperties.HEADER_STRING);

        String accessToken =
                header != null
                && header.startsWith(JWTProperties.TOKEN_PREFIX)
                ? header.substring(
                        JWTProperties.TOKEN_PREFIX.length())
                : null;

        if (accessToken == null) {
            unauthorized(response);
            return;
        }

        Member member;

        try {
            // 정상 Access Token
            DecodedJWT decoded =
                    verifyToken(accessToken, "ACCESS");

            member = resolveMember(decoded);

        } catch (TokenExpiredException e) {

            // Access Token 만료 시 Refresh Token 검증
            try {
                String refreshToken =
                        resolveTokenFromCookie(
                                request, "refresh_token");

                DecodedJWT decoded =
                        verifyToken(refreshToken, "REFRESH");

                member = resolveMember(decoded);

                // 만료된 Access Token과 Refresh Token의
                // 회원 고유 번호가 동일한지 확인
                DecodedJWT expiredAccess =
                        JWT.decode(accessToken);

                if (!"ACCESS".equals(
                        expiredAccess.getClaim("tokenType")
                                .asString())
                        || !Objects.equals(
                            expiredAccess.getClaim("memberId")
                                    .asLong(),
                            member.getMemberId())
                        || !Objects.equals(
                            expiredAccess.getSubject(),
                            member.getLoginId())) {

                    unauthorized(response);
                    return;
                }

                createAllToken(response, member);

            } catch (JWTVerificationException ex) {
                unauthorized(response);
                return;
            }

        } catch (JWTVerificationException e) {
            unauthorized(response);
            return;
        }

        authenticate(member);
        chain.doFilter(request, response);
    }

    // 소셜 로그인 임시 토큰 처리
    private void createSocialToken(
            HttpServletRequest request,
            HttpServletResponse response)
            throws IOException, ServletException {

        response.setContentType(
                "application/json; charset=UTF-8");

        String tempToken =
                resolveTokenFromCookie(request, "temp_token");

        Member member;

        try {
            DecodedJWT decoded =
                    verifyToken(tempToken, "TEMP");

            member = resolveMember(decoded);

        } catch (JWTVerificationException e) {
            unauthorized(response);
            return;
        }

        // 임시 토큰 쿠키 삭제
        ResponseCookie tempTokenCookie =
                ResponseCookie.from("temp_token", "")
                        .httpOnly(true)
                        .secure(true)
                        .path("/")
                        .sameSite("None")
                        .maxAge(0)
                        .build();

        response.addHeader(
                "Set-Cookie", tempTokenCookie.toString());

        // 정식 토큰 발급
        createAllToken(response, member);

        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());

        Map<String, Object> result =
                objectMapper.convertValue(member, Map.class);

        // 비밀번호 응답 제외
        result.remove("passwordHash");

        response.getWriter().write(
                objectMapper.writeValueAsString(result));
    }
}