package com.nabi.controller.plan;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.plan.PlanEndService;

/**
 * 끝난 플랜 보기 API (끝내기는 각 플랜 컨트롤러의 /end). 정시는 /jeongsiPlaner/... 로 같다
 * GET /naesinPlaner/endSummary?planId=                    종료 요약
 * GET /naesinPlaner/past?planId=                          지난 플랜 보기: 요약 + 주차 목록
 * GET /naesinPlaner/past/week?planId=&weekStart=2026-12-07 지난 플랜의 한 주 할 일
 * 실패하면 400과 {message}
 */
@RestController
public class PlanEndController {

	@Autowired
	private PlanEndService planEndService;

	private ResponseEntity<Map<String, Object>> summary(PrincipalDetails principalDetails, String type, Long planId) {
		try {
			return ResponseEntity.ok(planEndService.summary(principalDetails.getMember().getMemberId(), type, planId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(Map.of("message", e.getMessage() == null ? "요청을 처리하지 못했어요" : e.getMessage()));
		}
	}

	@GetMapping("/naesinPlaner/endSummary")
	public ResponseEntity<Map<String, Object>> naesinSummary(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("planId") Long planId) {
		return summary(principalDetails, "NAESIN", planId);
	}

	@GetMapping("/jeongsiPlaner/endSummary")
	public ResponseEntity<Map<String, Object>> jeongsiSummary(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("planId") Long planId) {
		return summary(principalDetails, "JEONGSI", planId);
	}

	@GetMapping("/naesinPlaner/past")
	public ResponseEntity<Map<String, Object>> naesinPast(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("planId") Long planId) {
		return call(() -> planEndService.past(principalDetails.getMember().getMemberId(), "NAESIN", planId));
	}

	@GetMapping("/jeongsiPlaner/past")
	public ResponseEntity<Map<String, Object>> jeongsiPast(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("planId") Long planId) {
		return call(() -> planEndService.past(principalDetails.getMember().getMemberId(), "JEONGSI", planId));
	}

	@GetMapping("/naesinPlaner/past/week")
	public ResponseEntity<Map<String, Object>> naesinPastWeek(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("planId") Long planId,
			@RequestParam("weekStart") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart) {
		return call(() -> planEndService.pastWeek(principalDetails.getMember().getMemberId(), "NAESIN", planId, weekStart));
	}

	@GetMapping("/jeongsiPlaner/past/week")
	public ResponseEntity<Map<String, Object>> jeongsiPastWeek(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("planId") Long planId,
			@RequestParam("weekStart") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart) {
		return call(() -> planEndService.pastWeek(principalDetails.getMember().getMemberId(), "JEONGSI", planId, weekStart));
	}

	private interface Call {
		Map<String, Object> run() throws Exception;
	}

	private static ResponseEntity<Map<String, Object>> call(Call c) {
		try {
			return ResponseEntity.ok(c.run());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(Map.of("message", e.getMessage() == null ? "요청을 처리하지 못했어요" : e.getMessage()));
		}
	}
}
