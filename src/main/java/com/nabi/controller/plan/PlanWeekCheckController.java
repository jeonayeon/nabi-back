package com.nabi.controller.plan;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.plan.PlanWeekCheckService;

/**
 * 월요일 주간 점검 API (내신·정시 같은 모양).
 * GET  /naesinPlaner/weekCheck/show          이번 주 점검 (없으면 AI로 만들어 저장)
 * POST /naesinPlaner/weekCheck/apply         body {checkId, ids: ["RATIO","ADD","DROP","CARRY"] 중 고른 것}
 * POST /naesinPlaner/weekCheck/keep?checkId= 그대로 두기
 * 정시는 /jeongsiPlaner/... 로 같다. 실패하면 400과 {message}
 */
@RestController
public class PlanWeekCheckController {

	@Autowired
	private PlanWeekCheckService planWeekCheckService;

	private static ResponseEntity<Map<String, Object>> fail(Exception e) {
		e.printStackTrace();
		return ResponseEntity.badRequest().body(Map.of("message", e.getMessage() == null ? "요청을 처리하지 못했어요" : e.getMessage()));
	}

	private static List<String> idsOf(Map<String, Object> body) {
		List<String> ids = new ArrayList<>();
		if (body.get("ids") instanceof List) {
			for (Object o : (List<?>) body.get("ids")) ids.add(String.valueOf(o));
		}
		return ids;
	}

	private ResponseEntity<Map<String, Object>> show(PrincipalDetails p, String type) {
		try {
			return ResponseEntity.ok(planWeekCheckService.show(p.getMember().getMemberId(), type));
		} catch (Exception e) {
			return fail(e);
		}
	}

	private ResponseEntity<Map<String, Object>> apply(PrincipalDetails p, String type, Map<String, Object> body) {
		try {
			Long checkId = Long.valueOf(String.valueOf(body.get("checkId")));
			return ResponseEntity.ok(planWeekCheckService.apply(p.getMember().getMemberId(), type, checkId, idsOf(body)));
		} catch (Exception e) {
			return fail(e);
		}
	}

	private ResponseEntity<Map<String, Object>> keep(PrincipalDetails p, String type, Long checkId) {
		try {
			return ResponseEntity.ok(planWeekCheckService.keep(p.getMember().getMemberId(), type, checkId));
		} catch (Exception e) {
			return fail(e);
		}
	}

	@GetMapping("/naesinPlaner/weekCheck/show")
	public ResponseEntity<Map<String, Object>> naesinShow(@AuthenticationPrincipal PrincipalDetails p) {
		return show(p, "NAESIN");
	}

	@PostMapping("/naesinPlaner/weekCheck/apply")
	public ResponseEntity<Map<String, Object>> naesinApply(@AuthenticationPrincipal PrincipalDetails p, @RequestBody Map<String, Object> body) {
		return apply(p, "NAESIN", body);
	}

	@PostMapping("/naesinPlaner/weekCheck/keep")
	public ResponseEntity<Map<String, Object>> naesinKeep(@AuthenticationPrincipal PrincipalDetails p, @RequestParam("checkId") Long checkId) {
		return keep(p, "NAESIN", checkId);
	}

	@GetMapping("/jeongsiPlaner/weekCheck/show")
	public ResponseEntity<Map<String, Object>> jeongsiShow(@AuthenticationPrincipal PrincipalDetails p) {
		return show(p, "JEONGSI");
	}

	@PostMapping("/jeongsiPlaner/weekCheck/apply")
	public ResponseEntity<Map<String, Object>> jeongsiApply(@AuthenticationPrincipal PrincipalDetails p, @RequestBody Map<String, Object> body) {
		return apply(p, "JEONGSI", body);
	}

	@PostMapping("/jeongsiPlaner/weekCheck/keep")
	public ResponseEntity<Map<String, Object>> jeongsiKeep(@AuthenticationPrincipal PrincipalDetails p, @RequestParam("checkId") Long checkId) {
		return keep(p, "JEONGSI", checkId);
	}
}
