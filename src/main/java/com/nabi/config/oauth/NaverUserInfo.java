package com.nabi.config.oauth;

import java.util.Map;



//9. NaverUserInfo : 네이버가 보내준 데이터를 우리 서비스에서 쓰기 편한 형태로 변환해주는 객체(DTO)



public class NaverUserInfo implements OAuth2UserInfo {
	
//	네이버 응답 구조
//	카카오와는 다르게 중첩되지 않고 평평하게 펼쳐져있다! 따라서 properties가 없다!
//	{
//	  "id": "abc123",
//	  "name": "홍길동",
//	  "nickname": "홍길동",
//	  "profile_image": "http://...",
//	  "email": "hong@naver.com"
//	}
	
	
	Map<String, Object> attributes;
	

	// 생성자
	public NaverUserInfo(Map<String, Object> attributes) {
		this.attributes = attributes;
	}

	
	
	// 1. 식별자(Provider)
	@Override
	public String getProviderId() {
		return (String)attributes.get("id");
	}

	@Override
	public String getProvider() {
		return "Naver";
	}

	
	
	// 2. 사용자 정보
	@Override
	public String getName() {
		return (String)attributes.get("name");
	}

	@Override
	public String getNickname() {
		return (String)attributes.get("nickname");
	}

	@Override
	public String getEmail() {
		return (String)attributes.get("email");
	}

	@Override
	public String getProfileImage() {
		return (String)attributes.get("profile_image");
	}

}
