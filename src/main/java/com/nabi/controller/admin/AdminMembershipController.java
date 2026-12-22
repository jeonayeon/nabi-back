package com.nabi.controller.admin;

import com.nabi.service.membership.PaymentQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.MembershipUserDto;
import com.nabi.service.admin.AdminMembershipService;
import com.nabi.util.PageInfo;

@RestController
public class AdminMembershipController {
    @Autowired
    private PaymentQueryService paymentQuery;

    @GetMapping("/admin/toss-test-orders")
    public ResponseEntity<?> recentTestOrders() {
        return ResponseEntity.ok(paymentQuery.recentTestOrders());
    }

	
	
	@Autowired
	private AdminMembershipService adminMembershipService;
	
	
	// 1. 
	@PostMapping("/admin/membershipList")
	public ResponseEntity<Map<String, Object>> membershipList(@RequestParam(name="page", defaultValue="1") int page) throws Exception {
		
		Map<String, Object> result = new HashMap<>();
		
		try {
			List<MembershipUserDto> membershipList = adminMembershipService.membershipList(page);
			PageInfo pageInfo = adminMembershipService.membershipPageInfo(page);
			
			result.put("membershipList", membershipList);
			result.put("pageInfo", pageInfo);
			
			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

}
