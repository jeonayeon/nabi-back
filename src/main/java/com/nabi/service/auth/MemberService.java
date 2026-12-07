package com.nabi.service.auth;

import java.util.List;
import java.util.Optional;

import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.MemberDto;
import com.nabi.dto.SchoolDto;

public interface MemberService {
	
	// 1. 회원가입 
	void join(MemberDto memberDto, MultipartFile profile) throws Exception;
	boolean doubleId(String id) throws Exception;
	boolean verifyEmail(String email) throws Exception;
	boolean checkEmailCode(String email, String emailCode) throws Exception;
	List<SchoolDto> searchSchool(String schoolKeyword) throws Exception;
	
	// 3. 아이디/비밀번호 찾기
	boolean findVerifyEmail(String name, String email) throws Exception;
	boolean findCheckEmailCode(String email, String emailCode) throws Exception;
	MemberDto findId(String name, String email) throws Exception;
	MemberDto findPassword(String name, String email) throws Exception;
	void changePassword(String loginId, String password) throws Exception;
	
	// 4. FCM 토큰 관련 

}
