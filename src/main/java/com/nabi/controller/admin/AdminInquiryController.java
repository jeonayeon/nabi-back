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

@RestController
public class AdminInquiryController {
	
	
	@Autowired
	private AdminInquiryService adminInquiryService;
	
	
	
	// 1.
	@PostMapping("/admin/inquiryList")
	public ResponseEntity<Map<String, Object>> inquiryList() throws Exception {
		
		Map<String, Object> result = new HashMap<>();
		
		try {
			List<InquiryDto> inquiryList = adminInquiryService.inquiryList();
			
			result.put("inquiryList", inquiryList);
			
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
}
	
