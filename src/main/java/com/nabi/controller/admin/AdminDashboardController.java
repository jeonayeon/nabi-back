package com.nabi.controller.admin;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.AdmissionResultDto;
import com.nabi.dto.AiCallLogDto;
import com.nabi.dto.InquiryDto;
import com.nabi.dto.JokboDto;
import com.nabi.dto.QuestionDto;
import com.nabi.service.admin.AdminDashboardService;



@RestController
public class AdminDashboardController {
	
	@Autowired
	private AdminDashboardService adminDashboardService;
	
	
	
	// 1. 전체 회원 수
	@GetMapping("/admin/dashboard/memberCount")
	public ResponseEntity<Long> memberCount() {
		
		try {
			return ResponseEntity.ok(adminDashboardService.memberCount());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 2. 등록 문제 수
	@GetMapping("/admin/dashboard/questionCount")
	public ResponseEntity<Long> questionCount() {
		
		try {
			return ResponseEntity.ok(adminDashboardService.questionCount());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}


	// 3. 등록 학교 수
	@GetMapping("/admin/dashboard/schoolCount")
	public ResponseEntity<Long> schoolCount() {
		
		try {
			return ResponseEntity.ok(adminDashboardService.schoolCount());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}


	// 4. AI 관련 모든 것 통째로 가져오기
	@GetMapping("/admin/dashboard/aiCallLogCost")
	public ResponseEntity<Long> aiCallLogCost() {
		
		try {
			return ResponseEntity.ok(adminDashboardService.aiCallLogCost());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@GetMapping("/admin/dashboard/aiCallLogDonutChart")
	public ResponseEntity<List<Map<String, Object>>> aiCallLogDonutChart() {
		
		try {
			return ResponseEntity.ok(adminDashboardService.aiCallLogDonutChart());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@GetMapping("/admin/dashboard/aiCallLogLineChart")
	public ResponseEntity<List<Map<String, Object>>> aiCallLogLineChart() {
		
		try {
			return ResponseEntity.ok(adminDashboardService.aiCallLogLineChart());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@GetMapping("/admin/dashboard/aiCallLogError")
	public ResponseEntity<List<AiCallLogDto>> aiCallLogError() {
		
		try {
			return ResponseEntity.ok(adminDashboardService.aiCallLogError());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}


	// 5. 미답변 문의
	@GetMapping("/admin/dashboard/inquiryPending")
	public ResponseEntity<List<InquiryDto>> inquiryPending() {
		
		try {
			return ResponseEntity.ok(adminDashboardService.inquiryPending());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 6. 검수 대기 족보
	@GetMapping("/admin/dashboard/jokboPending")
	public ResponseEntity<List<JokboDto>> jokboPending() {
		
		try {
			return ResponseEntity.ok(adminDashboardService.jokboPending());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 7. 검수 대기 문제
	@GetMapping("/admin/dashboard/questionPending")
	public ResponseEntity<List<QuestionDto>> questionPending() {
		
		try {
			return ResponseEntity.ok(adminDashboardService.questionPending());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 8. 대기 합격 인증
	@GetMapping("/admin/dashboard/admissionResultPending")
	public ResponseEntity<List<AdmissionResultDto>> admissionResultPending() {
		
		try {
			return ResponseEntity.ok(adminDashboardService.admissionResultPending());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 9. 처리 대기 건수 — 대시보드 탭 뱃지용
	@GetMapping("/admin/dashboard/pendingCounts")
	public ResponseEntity<Map<String, Long>> pendingCounts() {
		
		try {
			return ResponseEntity.ok(adminDashboardService.pendingCounts());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

}
