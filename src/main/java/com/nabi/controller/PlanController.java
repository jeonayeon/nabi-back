package com.nabi.controller;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.PlanMakeService;

@RestController
public class PlanController {
	
	@Autowired
	private PlanMakeService planMakeService;
	
	@PostMapping("/naesinPlaner/make")
	public ResponseEntity<List<Map<String, Object>>> naesinPlanerMake (@AuthenticationPrincipal PrincipalDetails princpalDetails) {
		try {
			return ResponseEntity.ok(planMakeService.getExamList(princpalDetails.getMember().getMemberId()));
		}catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/naesinPlaner/fill")
	public ResponseEntity<Map<String, Object>> naesinPlanerFill (@RequestBody Map<String, Object> data){
		try {
			return ResponseEntity.ok(planMakeService.fill(data));
		}catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
}
