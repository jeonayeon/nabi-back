package com.nabi.config.oauth;

import java.util.Map;



// 9. KakaoUserInfo : 카카오가 보내준 데이터를 우리 서비스에서 쓰기 편한 형태로 변환해주는 객체(DTO)



public class KakaoUserInfo implements OAuth2UserInfo {
	
	// 카카오 OAuth2 응답 구조
//	  {
//		"id": 123456789,          ← attributes.get("id")
//		"properties": {
//		    "nickname": "홍길동",    ← properties.get("nickname")
//		    "profile_image": "http://..."
//		 },
//		 "kakao_account": { ... }
//	  }
	
	
	private Map<String, Object> attributes;  // 카카오가 보내준 전체 사용자 정보 (id, properties, kakao_account 등 포함)
	private Map<String, Object> properties;  // attributes 안의 "properties" 항목 (닉네임, 프로필사진 등 기본 정보)

	
	// 생성자
	public KakaoUserInfo(Map<String, Object> attributes) {
		this.attributes = attributes;
		this.properties = (Map<String, Object>)attributes.get("properties");
	}
	
	
	
	// 1. 식별자(Provider) : 어느 소셜 서비스로 로그인했는가? (null이면 일반 로그인)
	@Override
	public String getProviderId() {
		return attributes.get("id").toString();
	}

	@Override
	public String getProvider() {
		return "Kakao";
	}

	
	
	// 2. 사용자 정보
	@Override
	public String getName() {
		return (String)properties.get("nickname");
	}

	@Override
	public String getNickname() {
		return (String)properties.get("nickname");
	}

	@Override
	public String getEmail() {

	    Object account = attributes.get("kakao_account");

	    if (!(account instanceof Map)) {
	        return null;
	    }

	    Map<?, ?> kakaoAccount = (Map<?, ?>) account;

	    // 유효하고 인증된 이메일만 사용
	    if (!Boolean.TRUE.equals(kakaoAccount.get("is_email_valid"))
	            || !Boolean.TRUE.equals(
	                    kakaoAccount.get("is_email_verified"))) {
	        return null;
	    }

	    Object email = kakaoAccount.get("email");

	    return email instanceof String
	            ? (String) email
	            : null;
	}

	@Override
	public String getProfileImage() {
		return (String)properties.get("profile_image");
	}

}
