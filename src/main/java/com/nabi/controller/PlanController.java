package com.nabi.controller;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.service.PlanMakeService;

@RestController
public class PlanController {
	
	@Autowired
	private PlanMakeService planMakeService;
	
	@PostMapping("/naesinPlaner/make")
	public ResponseEntity<Map<String, List<Map<String, Object>>>> naesinPlanerMake (Long id) {
		try {
			return ResponseEntity.ok(planMakeService.getExamList(id));
		}catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
}
