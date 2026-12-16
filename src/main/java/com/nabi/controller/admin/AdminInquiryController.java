package com.nabi.controller.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.InquiryDto;
import com.nabi.service.admin.AdminInquiryService;
import com.nabi.util.PageInfo;

@RestController
public class AdminInquiryController {
	
	
	@Autowired
	private AdminInquiryService adminInquiryService;
	
	
	
	// 1.
	@PostMapping("/admin/inquiryList")
	public ResponseEntity<Map<String, Object>> inquiryList(@RequestParam(name="page", defaultValue="1") int page) throws Exception {
		
		Map<String, Object> result = new HashMap<>();
		
		try {
			List<InquiryDto> inquiryList = adminInquiryService.inquiryList(page);
			PageInfo pageInfo = adminInquiryService.inquiryPageInfo(page);
			
			result.put("inquiryList", inquiryList);
			result.put("pageInfo", pageInfo);
			
			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}


	
	// 2. 
	@PostMapping("/admin/inquiryDetail")
	public ResponseEntity<InquiryDto> inquiryDetail(@RequestParam(name="inquiryId") Long inquiryId) throws Exception {
		
		try {
			return ResponseEntity.ok(adminInquiryService.inquiryDetail(inquiryId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	
	// 3.
	@PostMapping("/admin/inquiryAnswer")
	public ResponseEntity<Long> inquiryAnswer(@RequestParam(name="inquiryId") Long inquiryId,
											  @RequestParam(name="answer") String answer) {
		
		try {
			return ResponseEntity.ok(adminInquiryService.inquiryAnswer(inquiryId, answer));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
}
	
