package com.nabi.config.jwt;

import java.util.Date;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;



// 4. JWTToken : JWT 토큰(팔찌)을 만드는 클래스(공방) 



public class JWTToken {
   
   // Access 토큰
   public String makeAccessToken(String username) {
      return JWT.create() // 팔찌 만들기 시작!
               .withSubject(username) // 1) 팔찌에 이름을 먼저 적고, 
               .withIssuedAt(new Date(System.currentTimeMillis())) // 2) 발급 시간(지금 팔찌 만드는 시간) 적고,
               .withExpiresAt(new Date(System.currentTimeMillis()+JWTProperties.ACCESS_EXPIRATION_TIME)) // 3) 만료 시간도 적고,
               .sign(Algorithm.HMAC512(JWTProperties.SECRET)); // 4) 마지막으로 (시크릿 키로 만든) 도장을 찍고 팔찌를 완성한다!
   }
   
   // Refresh 토큰
   public String makeRefreshToken(String username) {
      return JWT.create() 
               .withSubject(username) 
               .withIssuedAt(new Date(System.currentTimeMillis())) 
               .withExpiresAt(new Date(System.currentTimeMillis()+JWTProperties.REFRESH_EXPIRATION_TIME))
               .sign(Algorithm.HMAC512(JWTProperties.SECRET));
   }

}
