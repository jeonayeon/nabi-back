package com.nabi.service.auth;

import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.MemberDto;

public interface MemberService {
	
	// 1. 회원가입 
	void join(MemberDto memberDto, MultipartFile profile) throws Exception;
	boolean doubleId(String id) throws Exception;
	boolean verifyEmail(String email) throws Exception;
	boolean checkEmailCode(String email, String emailCode) throws Exception;
	
	// 3. FCM 토큰 관련 

}
