package com.nabi.controller.admin;

import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.MemberDto;
import com.nabi.dto.UsageDto;
import com.nabi.service.admin.AdminMemberService;
import com.nabi.util.PageInfo;



@RestController
public class AdminMemberController {
	
	
	@Autowired
	private AdminMemberService adminMemberService;
	
	
	// 1. 전체 목록 조회
	@PostMapping("/admin/memberList")
	public ResponseEntity<Map<String, Object>> memberList(@RequestParam(name="keyword", required=false) String keyword,
														  @RequestParam(name="schoolLevel", required=false) String schoolLevel,
														  @RequestParam(name="membership", required=false) String membership,
														  @RequestParam(name="status", required=false) String status,
														  @RequestParam(name="page", required=false, defaultValue="1") Integer page) {
		
		Map<String, Object> memberList = new HashMap<>();
		PageInfo pageInfo = new PageInfo(page);
		
		try {
			memberList.put("memberList", adminMemberService.memberList(keyword, schoolLevel, membership, status, pageInfo));
			memberList.put("keyword", keyword);
			memberList.put("schoolLevel", schoolLevel);
			memberList.put("membership", membership);
			memberList.put("status", status);
			memberList.put("pageInfo", pageInfo);
			
			return ResponseEntity.ok(memberList);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
		
	}
	
	
	// 2. 세부 조회
	@PostMapping("/admin/memberDetail")
	public ResponseEntity<Map<String, Object>> memberDetail(@RequestParam(name="memberId") Long memberId) {
		
		Map<String, Object> result = new HashMap<>();
		
		try {
			MemberDto memberDto = adminMemberService.memberDetail(memberId);
			UsageDto usageDto = adminMemberService.usage(memberId);
			
			result.put("memberDto", memberDto);
			result.put("usageDto", usageDto);
			
			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	
	
	// 3. 이용 정지와 정지 해제
	@PostMapping("/admin/memberSuspend")
	public ResponseEntity<Long> memberSuspend(@RequestParam(name="memberId") Long memberId,
											  @RequestParam(name="reason") String reason) {
		
		try {
			return ResponseEntity.ok(adminMemberService.memberSuspend(memberId, reason));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/admin/memberUnSuspend")
	public ResponseEntity<Long> memberUnSuspend(@RequestParam(name="memberId") Long memberId) {
		
		try {
			return ResponseEntity.ok(adminMemberService.memberUnSuspend(memberId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	
	
}
