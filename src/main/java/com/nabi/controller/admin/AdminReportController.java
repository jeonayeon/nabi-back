package com.nabi.controller.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.ReportDto;
import com.nabi.service.admin.AdminReportService;
import com.nabi.util.PageInfo;



@RestController
public class AdminReportController {
	
	@Autowired
	private AdminReportService adminReportService;
	
	
	
	// 1. 전체 목록 조회
	@PostMapping("/admin/reportList")
	public ResponseEntity<Map<String, Object>> reportList(@RequestParam(name="page", defaultValue="1") int page) {
		
		Map<String, Object> result = new HashMap<>();
		
		try {
			List<ReportDto> reportList = adminReportService.reportList(page);
			PageInfo pageInfo = adminReportService.reportPageInfo(page);
			
			result.put("reportList", reportList);
			result.put("pageInfo", pageInfo);
			
			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
		
	}
	
	
	// 2. 세부 조회
	@PostMapping("/admin/reportDetail")
	public ResponseEntity<ReportDto> reportDetail(@RequestParam(name="reportId") Long reportId) {
		
		try {
			return ResponseEntity.ok(adminReportService.reportDetail(reportId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	
	// 3. 
	@PostMapping("/admin/reportAnswer")
	public ResponseEntity<Long> reportAnswer(@RequestParam(name="reportId") Long reportId,
											 @RequestParam(name="answer") String answer) {
		
		try {
			return ResponseEntity.ok(adminReportService.reportAnswer(reportId, answer));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

}
