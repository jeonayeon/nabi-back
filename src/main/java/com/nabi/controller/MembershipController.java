package com.nabi.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.MembershipDto;
import com.nabi.dto.membership.MembershipCurrentDto;
import com.nabi.service.membership.MembershipService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/membership")
public class MembershipController {

    private final MembershipService membershipService;

    // ========================================
    // 1. 이용 가능한 요금제 목록 조회
    // ========================================

    @GetMapping("/plans")
    public ResponseEntity<List<MembershipDto>> getMembershipPlans() {

        return ResponseEntity.ok(
                membershipService.getMembershipPlans()
        );
    }

    // ========================================
    // 2. 로그인 회원의 현재 이용권 조회
    // ========================================

    @GetMapping("/current")
    public ResponseEntity<MembershipCurrentDto> getCurrentMembership(
            @AuthenticationPrincipal PrincipalDetails principalDetails) {

        if (principalDetails == null) {
            return ResponseEntity.status(401).build();
        }

        Long memberId =
                principalDetails.getMember().getMemberId();

        return ResponseEntity.ok(
                membershipService.getCurrentMembership(memberId)
        );
    }
    
	 // ========================================
	 // 3. 이용 기간 변경 예약
	 // ========================================
	
	 @PostMapping("/change-period")
	 public ResponseEntity<Void> changeMembershipPeriod(
	         @AuthenticationPrincipal PrincipalDetails principalDetails,
	         @RequestParam("membershipId") Long membershipId) {
	
	     if (principalDetails == null) {
	         return ResponseEntity.status(401).build();
	     }
	
	     Long memberId =
	             principalDetails.getMember().getMemberId();
	
	     membershipService.changeMembershipPeriod(
	             memberId,
	             membershipId);
	
	     return ResponseEntity.ok().build();
	 }
	 
	//========================================
	//4. 구독 해지 예약
	//========================================
	
	@PostMapping("/cancel")
	public ResponseEntity<Void> cancelMembership(
	      @AuthenticationPrincipal PrincipalDetails principalDetails) {
	
	  if (principalDetails == null) {
	      return ResponseEntity.status(401).build();
	  }
	
	  Long memberId =
	          principalDetails.getMember().getMemberId();
	
	  membershipService.cancelMembership(memberId);
	
	  return ResponseEntity.ok().build();
	}
}