package com.nabi.auth;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;

import com.nabi.entity.Member;

import lombok.Data;
import lombok.RequiredArgsConstructor;



// 1. PrincipalDetails : (사용자 정보를 담는) 신분증



@Data
@RequiredArgsConstructor
public class PrincipalDetails implements UserDetails, OAuth2User {
	
	final private Member member; // id로 DB에서 찾아온 사용자 정보
	
	private Map<String, Object> attributes; // 카카오나 네이버로부터 받은 사용자 정보 중 attributes
	
	
	
	// 1. 생성자
	public PrincipalDetails(Member member, Map<String, Object> attributes) {
		this.member = member;
	}

	

	// 2. getter
	//   1) get권한 : 스프링 시큐리티가 "이 사람 권한이 뭐야?" 하고 물으면, 권한을 GrantedAuthority 객체로 collect 배열에 담아서 돌려줌!
	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		Collection<GrantedAuthority> collect = new ArrayList<>();
		collect.add(()->"ROLE_"+member.getRole());
		return collect;
	}

	//   2) get비밀번호
	@Override
	public String getPassword() {
		return member.getPasswordHash();
	}

	//   3) get아이디
	@Override
	public String getUsername() {
		return member.getLoginId();
	}
	
	//   4) get(소셜로그인)프로필속성
	@Override
	public Map<String, Object> getAttributes() {
		return attributes;
	}
	
	//   5) get(소셜로그인)이름
	@Override
	public String getName() {
		return null;
	}
	
	

	// 3. 상태 체크
	@Override
	public boolean isAccountNonExpired() {  // 계정이 만료되진 않았는가?
		return true;
	}

	@Override
	public boolean isAccountNonLocked() {  // SUSPENDED 상태면 잠김 처리 → 로그인 차단
		return !"SUSPENDED".equals(member.getStatus());
	}

	@Override
	public boolean isCredentialsNonExpired() {  // 
		return true;
	}

	@Override
	public boolean isEnabled() {  // 
		return true;
	}
	
	
	

}
