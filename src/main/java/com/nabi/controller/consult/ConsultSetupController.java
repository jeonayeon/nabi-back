package com.nabi.controller.consult;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.consult.ConsultSetupService;

@RestController
public class ConsultSetupController {
	
	@Autowired
	private ConsultSetupService consultSetupService;
	
	// 상담 설정 화면 데이터
	@GetMapping("/consult/setup")
	public ResponseEntity<Map<String, Object>> getSetup(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultSetupService.getSetup(memberId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 상담 시작 → consultId
	@PostMapping("/consult/start")
	public ResponseEntity<Long> startConsult(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody Map<String, Object> body) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultSetupService.startConsult(memberId, body));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
}
