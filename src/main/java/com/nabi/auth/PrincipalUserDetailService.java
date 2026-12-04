package com.nabi.auth;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;



// 2. PrincipalUserDetailService : 매표소 막내, DB에서 id로 사용자를 조회해 Spring Security가 인증에 사용할 UserDetails(=PrincipalDetails) 객체를 반환하는 서비스 



@Service
public class PrincipalUserDetailService implements UserDetailsService {
	
	@Autowired
	private MemberRepository memberRepository;
	
	
	
	// 1. loginProcessingUrl("/loginProc") 요청이 오면 Spring Security가 자동으로 loadUserByUsername()을 호출
	@Override
	public UserDetails loadUserByUsername(String LoginId) throws UsernameNotFoundException {
		
		Member member = memberRepository.findByLoginId(LoginId).orElseThrow(()->new UsernameNotFoundException(LoginId));
		return new PrincipalDetails(member);
	}

}
