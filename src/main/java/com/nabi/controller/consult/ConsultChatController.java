package com.nabi.controller.consult;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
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
	
	// 상담 상세 - 화면 들어오면 report보다 먼저 호출
	@GetMapping("/consult/detail/{consultId}")
	public ResponseEntity<Map<String, Object>> consultDetail(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long consultId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultChatService.getDetail(memberId, consultId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 내 상담 목록 
	@GetMapping("/consult/list")
	public ResponseEntity<List<Map<String, Object>>> consultList(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam(required = false) String type) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultChatService.getList(memberId, type));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 대화 - 저장 없음
	@PostMapping("/consult/chat/{consultId}")
	public ResponseEntity<Map<String, Object>> consultChat(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long consultId,
			@RequestBody Map<String, Object> body) {
		try {
			Long memberId = principal.getMember().getMemberId();
			String question = body.get("question") == null ? "" : body.get("question").toString();
			List<Map<String, Object>> history = (List<Map<String, Object>>) body.get("history");
			return ResponseEntity.ok(consultChatService.sendChat(memberId, consultId, question, history));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	
}
