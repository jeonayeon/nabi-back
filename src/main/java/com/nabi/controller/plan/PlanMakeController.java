package com.nabi.controller.plan;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.PlanMakeService;

@RestController
public class PlanMakeController {
	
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
	
	@PostMapping("/naesinPlaner/toc")
	public ResponseEntity<Map<String, Object>> naesinPlanerToc (@RequestParam("photos") List<MultipartFile> photos,
													            @RequestParam String subject,
													            @RequestParam String bookTitle,
													            @RequestParam String bookType) {
		try {
			return ResponseEntity.ok(planMakeService.toc(photos, subject, bookTitle, bookType));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/naesinPlaner/interpret")
	public ResponseEntity<Map<String, Object>> interpret(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planMakeService.interpret(body));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	    
	}
	
	@PostMapping("/naesinPlaner/ratio")
	public ResponseEntity<Map<String, Object>> ratio(@RequestBody Map<String, Object> body) {
	    try {
	        return ResponseEntity.ok(planMakeService.ratio(body));
	    } catch(Exception e) {
	        e.printStackTrace();
	        return ResponseEntity.badRequest().body(null);
	    }
	}
	
	@PostMapping("/naesinPlaner/plan")
	public ResponseEntity<Map<String, Object>> plan(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planMakeService.plan(body));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}	
	
	@PostMapping("/naesinPlaner/draft")
	public ResponseEntity<Map<String, Object>> draft(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planMakeService.draft(body));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/naesinPlaner/confirm")
	public ResponseEntity<Map<String, Object>> confirm(@RequestBody Map<String, Object> req, @AuthenticationPrincipal PrincipalDetails principalDetails) {
		try {
			return ResponseEntity.ok(planMakeService.confirm(req, principalDetails.getMember().getMemberId()));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

}
