package com.nabi.controller.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.QuestionDto;
import com.nabi.service.admin.AdminQuestionService;
import com.nabi.util.PageInfo;





@RestController
public class AdminQuestionController {
	
	
	@Autowired
	private AdminQuestionService adminQuestionService;
	
	
	
	// 1. 
	@PostMapping("/admin/questionList")
	public ResponseEntity<Map<String, Object>> questionList(@RequestParam(name="keyword", required=false) String keyword,
															@RequestParam(name="schoolLevel", required=false) String schoolLevel,
															@RequestParam(name="gradeLevel", required=false) Integer gradeLevel,
															@RequestParam(name="subjectName", required=false) String subjectName,
															@RequestParam(name="reviewStatus", required=false) String reviewStatus,
															@RequestParam(name="page", required=false) Integer page) {
		
		Map<String, Object> result = new HashMap<>();
		PageInfo pageInfo = new PageInfo(page);
		
		try {
			List<QuestionDto> questionList = adminQuestionService.questionList(keyword, schoolLevel, gradeLevel, subjectName, reviewStatus, pageInfo);
			
			result.put("questionList", questionList);
			result.put("keyword", keyword);
			result.put("schoolLevel", schoolLevel);
			result.put("gradeLevel", gradeLevel);
			result.put("subjectName", subjectName);
			result.put("reviewStatus", reviewStatus);
			result.put("pageInfo", pageInfo);
			
			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	
	// 2. 
	@PostMapping("/admin/questionDetail")
	public ResponseEntity<QuestionDto> questionDetail(@RequestParam(name="questionId") Long questionId) {
		
		try {
			return ResponseEntity.ok(adminQuestionService.questionDetail(questionId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	
	// 3.
	@PostMapping("/admin/questionReject")
	public ResponseEntity<Long> questionReject(@RequestParam(name="questionId") Long questionId,
											   @RequestParam(name="rejectReason") String rejectReason) {
		
		try {
			return ResponseEntity.ok(adminQuestionService.questionReject(questionId, rejectReason));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/admin/questionApprove")
	public ResponseEntity<Long> questionApprove(@RequestParam(name="questionId") Long questionId) {
		
		try {
			return ResponseEntity.ok(adminQuestionService.questionApprove(questionId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
							


}
