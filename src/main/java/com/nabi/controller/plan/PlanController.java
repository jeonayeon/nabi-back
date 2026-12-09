package com.nabi.controller.plan;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.PlanService;

@RestController
public class PlanController {
	
	@Autowired
	private PlanService planService;
	
	@GetMapping("/naesinPlaner/week")
	public ResponseEntity<Map<String, Object>> week(
			@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("type") String type,
			@RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		try {
			return ResponseEntity.ok(planService.week(principalDetails.getMember().getMemberId(), type, date));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	@GetMapping("/naesinPlaner/isActive")
	public ResponseEntity<Boolean> isActive(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("type") String type) {
		try {
			boolean active = planService.isActive(principalDetails.getMember().getMemberId(), type);
			return ResponseEntity.ok(active);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@GetMapping("/naesinPlaner/pastPlan")
	public ResponseEntity<List<Map<String, Object>>> pastPlan(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("type") String type) {
		try {
			return ResponseEntity.ok(planService.pastPlan(principalDetails.getMember().getMemberId(), type));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
}
