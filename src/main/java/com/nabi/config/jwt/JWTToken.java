package com.nabi.config.jwt;

import java.util.Date;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;

// 4. JWTToken : JWT 토큰(팔찌)을 만드는 클래스(공방)
public class JWTToken {

    // Access 토큰
    public String makeAccessToken(String username) {
        return JWT.create()
                .withSubject(username)
                .withIssuedAt(new Date(System.currentTimeMillis()))
                .withExpiresAt(new Date(System.currentTimeMillis()
                        + JWTProperties.ACCESS_EXPIRATION_TIME))
                .sign(Algorithm.HMAC512(JWTProperties.SECRET));
    }

    // Refresh 토큰
    public String makeRefreshToken(String username) {
        return JWT.create()
                .withSubject(username)
                .withIssuedAt(new Date(System.currentTimeMillis()))
                .withExpiresAt(new Date(System.currentTimeMillis()
                        + JWTProperties.REFRESH_EXPIRATION_TIME))
                .sign(Algorithm.HMAC512(JWTProperties.SECRET));
    }
}