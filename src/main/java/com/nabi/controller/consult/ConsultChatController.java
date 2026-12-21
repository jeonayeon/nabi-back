package com.nabi.controller.consult;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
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
import com.nabi.service.consult.ConsultCreditService;

@RestController
public class ConsultChatController {
	
	@Autowired
	private ConsultChatService consultChatService;
	@Autowired
	private ConsultCreditService consultCreditService; // [입시 크레딧] 추가
	
	// [입시 크레딧] 추가: 크레딧 부족 · 사용 불가 응답 - 크레딧 서비스의 상태 번호 그대로 + {status, error, message}
	//   (다른 크레딧 기능과 같은 모양 · 부족은 409. "만드는 중" 409는 body가 없어서 프론트가 message 유무로 구분)
	static ResponseEntity<Map<String, Object>> creditError(ConsultCreditService.CreditException e) {
		return ResponseEntity.status(e.getStatus()).body(ConsultCreditService.errorBody(e));
	}
	
	// [입시 크레딧] 추가: 화면 안내용 - 기능별 크레딧 금액 + 남은 크레딧
	//   {start, chat, chatTable, summary, roadmap, remaining}
	@GetMapping("/consult/credit-policy")
	public ResponseEntity<Map<String, Object>> creditPolicy(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			return ResponseEntity.ok(consultCreditService.policy(principal.getMember().getMemberId()));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 지금 첫 답변을 만들고 있는 상담 번호들 - 같은 상담 동시 요청 막기 (돈 두 번 방지)
	private final Set<Long> making = ConcurrentHashMap.newKeySet();
	// 지금 끝내는 중인 상담 - 두 번 눌러도 요약은 한 번만 (돈 두 번 방지)
	private final Set<Long> ending = ConcurrentHashMap.newKeySet();
	
	
	// 첫 상담 답변 - 상담 화면 들어오면 호출
	@PostMapping("/consult/report/{consultId}")
	public ResponseEntity<Map<String, Object>> consultReport(
			@AuthenticationPrincipal PrincipalDetails principal, 
			@PathVariable Long consultId) {
		// 이미 만드는 중이면 바로 409 - 프론트가 잠시 뒤 다시 물어봄
		if(!making.add(consultId)) {
			return ResponseEntity.status(HttpStatus.CONFLICT).build();
		}
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultChatService.makeReport(memberId, consultId));
		} catch(ConsultCreditService.CreditException e) {
			// [입시 크레딧] 크레딧 부족(409) · 사용 불가(403) → {status, error, message}
			return creditError(e);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		} finally {
			making.remove(consultId); // 성공이든 실패든 끝나면 빼기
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
			return ResponseEntity.ok(consultChatService.sendChat(memberId, consultId, question));
		} catch(ConsultCreditService.CreditException e) {
			// [입시 크레딧] 크레딧 부족(409) · 사용 불가(403) → {status, error, message}
			return creditError(e);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 상담 끝내기 - 전체 대화 요약 만들고 끝난 상담으로
	@PostMapping("/consult/end/{consultId}")
	public ResponseEntity<Map<String, Object>> consultEnd(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long consultId) {
		if(!ending.add(consultId)) {
			return ResponseEntity.status(HttpStatus.CONFLICT).build();
		}
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultChatService.endConsult(memberId, consultId));
		} catch(ConsultCreditService.CreditException e) {
			// [입시 크레딧] 크레딧 부족(409) · 사용 불가(403) → {status, error, message}
			return creditError(e);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		} finally {
			ending.remove(consultId);
		}
	}	
}
