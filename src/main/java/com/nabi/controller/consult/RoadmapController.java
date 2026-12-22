package com.nabi.controller.consult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.consult.ConsultCreditService;
import com.nabi.service.consult.RoadmapService;

@RestController
public class RoadmapController {

	@Autowired
	private RoadmapService roadmapService;
	
	
	// 새로 만들기 팝업 - 고를 수 있는 상담 (type: SUSI / JEONGSI)
	@GetMapping("/consult/roadmap/consults")
	public ResponseEntity<List<Map<String, Object>>> listPick(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam("type") String type) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(roadmapService.pickList(memberId, type));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 버전 목록
	@GetMapping("/consult/roadmap/versions")
	public ResponseEntity<List<Map<String, Object>>> listVersion(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam("type") String type) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(roadmapService.versionList(memberId, type));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}	
	
	// 로드맵 하나 - roadmapId 없으면 지금 버전
	@GetMapping("/consult/roadmap/detail")
	public ResponseEntity<Map<String, Object>> detailRoadmap(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam("type") String type,
			@RequestParam(name="roadmapId", required = false) Long roadmapId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(roadmapService.roadmapDetail(memberId, type, roadmapId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}	
	
	
	// 지금 로드맵 만드는 회원 - 버튼 두 번 눌러서 LLM 두 번 부르는 것 막기
	private final Set<Long> making = ConcurrentHashMap.newKeySet();
	
	// 로드맵 만들기 - body {type, consultIds}
	@PostMapping("/consult/roadmap/make")
	public ResponseEntity<Object> makeRoadmap(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody Map<String, Object> body) {
		Long memberId = principal.getMember().getMemberId();
		// 이미 만드는 중이면 409 → 화면은 "만드는 중이에요"
		if(!making.add(memberId)) {
			return ResponseEntity.status(HttpStatus.CONFLICT).build();
		}
		try {
			String type = String.valueOf(body.get("type"));
			List<Long> consultIds = new ArrayList<>();
			for(Object o : (List<?>) body.get("consultIds"))
				consultIds.add(Long.valueOf(o.toString()));			
			return ResponseEntity.ok(roadmapService.makeRoadmap(memberId, type, consultIds));
		} catch(ConsultCreditService.CreditException e) {
			// [입시 크레딧] 크레딧 부족(409) · 사용 불가(403) → {status, error, message} (다른 크레딧 기능과 같은 모양)
			return ResponseEntity.status(e.getStatus()).body(ConsultCreditService.errorBody(e));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		} finally {
			making.remove(memberId); // 성공 · 실패 상관없이 풀어줌
		}
	}
	
	
	// 지금 만드는 학교별 할 일 - "로드맵번호-학교번호" (같은 학교를 연달아 눌러도 한 번만)
	private final Set<String> planning = ConcurrentHashMap.newKeySet();
	
	// 목표 학교 하나의 학기별 할 일 - body {roadmapId, idx}
	// 저장된 게 있으면 바로, 없으면 LLM으로 만들어서 저장 후 돌려줌
	@PostMapping("/consult/roadmap/plan")
	public ResponseEntity<Object> planRoadmap(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody Map<String, Object> body) {
		Long memberId = principal.getMember().getMemberId();
		Long roadmapId;
		int idx;
		try {
			roadmapId = Long.valueOf(String.valueOf(body.get("roadmapId")));
			idx = Integer.parseInt(String.valueOf(body.get("idx")));
		} catch(Exception e) {
			return ResponseEntity.badRequest().body("잘못된 요청이에요");
		}
		
		String key = roadmapId + "-" + idx;
		if(!planning.add(key)) {
			return ResponseEntity.status(HttpStatus.CONFLICT).build();
		}
		try {
			return ResponseEntity.ok(roadmapService.roadmapPlan(memberId, roadmapId, idx));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		} finally {
			planning.remove(key);
		}
	}
}