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
import com.nabi.service.consult.RoadmapService;

@RestController
public class RoadmapController {

	@Autowired
	private RoadmapService roadmapService;
	
	
	// 새로 만들기 팝업 - 고를 수 있는 상담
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
	
	
	// 지금 로드맵 만드는 회원 - 중복 방지
	private final Set<Long> making = ConcurrentHashMap.newKeySet();
	
	// 로드맵 만들기
	@PostMapping("/consult/roadmap/make")
	public ResponseEntity<Object> makeRoadmap(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody Map<String, Object> body) {
		Long memberId = principal.getMember().getMemberId();
		if(!making.add(memberId)) {
			return ResponseEntity.status(HttpStatus.CONFLICT).build();
		}
		try {
			String type = String.valueOf(body.get("type"));
			List<Long> consultIds = new ArrayList<>();
			for(Object o : (List<?>) body.get("consultIds"))
				consultIds.add(Long.valueOf(o.toString()));			
			return ResponseEntity.ok(roadmapService.makeRoadmap(memberId, type, consultIds));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		} finally {
			making.remove(memberId);
		}
	}		
	
	
}
