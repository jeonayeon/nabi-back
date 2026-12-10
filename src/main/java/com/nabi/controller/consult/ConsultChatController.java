package com.nabi.controller.consult;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.consult.ConsultChatService;

@RestController
public class ConsultChatController {
	
	@Autowired
	private ConsultChatService consultChatService;
	
	// 첫 상담 답변 - 상담 화면 들어오면 호출
	@PostMapping("/consult/report/{consultId}")
	public ResponseEntity<Map<String, Object>> consultReport(
			@AuthenticationPrincipal PrincipalDetails principal, 
			@PathVariable Long consultId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultChatService.makeReport(memberId, consultId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
		
	}
}
