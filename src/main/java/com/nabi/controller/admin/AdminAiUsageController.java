package com.nabi.controller.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.AiCallLogDto;
import com.nabi.dto.AiUsageDto;
import com.nabi.service.admin.AdminAiUsageService;
import com.nabi.util.PageInfo;




@RestController
public class AdminAiUsageController {
	
	@Autowired
	private AdminAiUsageService adminAiUsageService;
	
	
	@PostMapping("/admin/aiUsageList")
	public ResponseEntity<List<AiUsageDto>> aiUsageList() {
		
		try {
			return ResponseEntity.ok(adminAiUsageService.aiUsageList());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	
	@PostMapping("/admin/aiErrorList")
	public ResponseEntity<Map<String, Object>> aiErrorList(@RequestParam(name="page", defaultValue="1") Integer page) {
		
		Map<String, Object> result = new HashMap<>();
		
		try {
			List<AiCallLogDto> aiErrorList = adminAiUsageService.aiErrorList(page);
			PageInfo pageInfo = adminAiUsageService.aiUsagePageInfo(page);
			
			result.put("aiErrorList", aiErrorList);
			result.put("pageInfo", pageInfo);
			
			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	
	@PostMapping("/admin/aiErrorResolve")
	public ResponseEntity<Void> aiErrorResolve(@RequestParam(name="callId") Long callId, 
											   @RequestParam(name="memo") String memo) {
		
		try {
			adminAiUsageService.aiErrorResolve(callId, memo);
			return ResponseEntity.ok().build();
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
}
