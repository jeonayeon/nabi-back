package com.nabi.controller.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.MembershipUserDto;
import com.nabi.service.admin.AdminMembershipService;

@RestController
public class AdminMembershipController {
	
	
	@Autowired
	private AdminMembershipService adminMembershipService;
	
	
	// 1. 
	@PostMapping("/admin/membershipList")
	public ResponseEntity<Map<String, Object>> membershipList() {
		
		Map<String, Object> result = new HashMap<>();
		
		try {
			List<MembershipUserDto> membershipList = adminMembershipService.membershipList();
			
			result.put("membershipList", membershipList);
			
			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

}
