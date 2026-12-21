package com.nabi.controller.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.AdmissionResultDto;
import com.nabi.service.admin.AdminCertService;
import com.nabi.util.PageInfo;





@RestController
public class AdminCertController {
	
	@Autowired
	private AdminCertService adminCertService;
	
	
	// 1. 
	@PostMapping("/admin/certList")
	public ResponseEntity<Map<String, Object>> certList(@RequestParam(name="page", defaultValue="1") int page) throws Exception {
		
		Map<String, Object> result = new HashMap<>();
		
		try {
			List<AdmissionResultDto> certList = adminCertService.certList(page);
			PageInfo pageInfo = adminCertService.certPageInfo(page);

			result.put("certList", certList);
			result.put("pageInfo", pageInfo);
			// 전체 카운트 — 프론트 카드에서 사용
			result.put("pendingCount", adminCertService.countByVerificationStatus("PENDING"));
			result.put("waitCouponCount", adminCertService.countByCouponStatus("WAIT"));

			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	
	// 2. 
	@PostMapping("/admin/certDetail")
	public ResponseEntity<AdmissionResultDto> certDetail(@RequestParam(name="proofId") Long proofId) throws Exception {
		
		try {
			return ResponseEntity.ok(adminCertService.certDetail(proofId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	
	// 3. 
	@PostMapping("/admin/certApprove")
	public ResponseEntity<Long> certApprove(@RequestParam(name="proofId") Long proofId) throws Exception {
		
		try {
			return ResponseEntity.ok(adminCertService.certApprove(proofId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/admin/certReject")
	public ResponseEntity<Long> certReject(@RequestParam(name="proofId") Long proofId,
										   @RequestParam(name="rejectReason") String rejectReason) throws Exception {
		
		try {
			return ResponseEntity.ok(adminCertService.certReject(proofId, rejectReason));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
}
