package com.nabi.config.jwt;

import java.util.Date;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;

// JWT 토큰 생성
public class JWTToken {

    // Access 토큰
    public String makeAccessToken(String username, Long memberId) {
        return JWT.create()
                .withSubject(username)
                .withClaim("memberId", memberId)
                .withClaim("tokenType", "ACCESS")
                .withIssuedAt(new Date(System.currentTimeMillis()))
                .withExpiresAt(new Date(System.currentTimeMillis()
                        + JWTProperties.ACCESS_EXPIRATION_TIME))
                .sign(Algorithm.HMAC512(JWTProperties.SECRET));
    }

    // Refresh 토큰
    public String makeRefreshToken(String username, Long memberId) {
        return JWT.create()
                .withSubject(username)
                .withClaim("memberId", memberId)
                .withClaim("tokenType", "REFRESH")
                .withIssuedAt(new Date(System.currentTimeMillis()))
                .withExpiresAt(new Date(System.currentTimeMillis()
                        + JWTProperties.REFRESH_EXPIRATION_TIME))
                .sign(Algorithm.HMAC512(JWTProperties.SECRET));
    }

    // 소셜 로그인 임시 토큰 (1분)
    public String makeTempToken(String username, Long memberId) {
        return JWT.create()
                .withSubject(username)
                .withClaim("memberId", memberId)
                .withClaim("tokenType", "TEMP")
                .withIssuedAt(new Date(System.currentTimeMillis()))
                .withExpiresAt(new Date(System.currentTimeMillis()
                        + 60_000L))
                .sign(Algorithm.HMAC512(JWTProperties.SECRET));
    }
}