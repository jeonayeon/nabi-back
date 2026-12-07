package com.nabi.controller.auth;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.MemberDto;
import com.nabi.entity.EmailVerification;
import com.nabi.service.auth.MemberService;



@RestController
public class MemberController {
	
	@Autowired
	private MemberService memberService;
	
	
	
	// 1. 회원가입
	@PostMapping("/join")
	public ResponseEntity<Boolean> join(MemberDto memberDto, @RequestParam(name="profile", required=false) MultipartFile profile) {
		
		try {
			memberService.join(memberDto, profile);
			return ResponseEntity.ok(true);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/join/doubleId")
	public ResponseEntity<Boolean> doubleId(@RequestParam("id") String id) {
		
		try {
			return ResponseEntity.ok(memberService.doubleId(id));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/join/verifyEmail")
	public ResponseEntity<Boolean> verifyEmail(@RequestParam("email") String email) {
		
		try {
			return ResponseEntity.ok(memberService.verifyEmail(email));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/join/checkEmailCode")
	public ResponseEntity<Boolean> checkEmailCode(@RequestParam("email") String email,
												  @RequestParam("emailCode") String emailCode) {
		
		try {
			return ResponseEntity.ok(memberService.checkEmailCode(email, emailCode));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	
		
	// 2. 로그인
	// JwtAuthenticationFilter가 /login 요청을 가로채서 처리 (컨트롤러 불필요)
	
	

	// 3. 

}
