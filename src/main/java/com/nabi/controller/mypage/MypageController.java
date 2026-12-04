package com.nabi.controller.mypage;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.InquiryDto;
import com.nabi.dto.SchoolDto;
import com.nabi.dto.mypage.MyPageInfoDto;
import com.nabi.service.mypage.MypageService;

@RestController
public class MypageController {
	
	@Autowired
	private MypageService mypageService;
	
	@GetMapping("/mypage/myprofile")
	public ResponseEntity<MyPageInfoDto> myprofile(@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(mypageService.mypageInfo(memberId));
 		} catch(Exception e) {
 			e.printStackTrace();
 			return ResponseEntity.badRequest().build();
 		}
	}
	
	@PostMapping("/mypage/profileModify")
	public ResponseEntity<Boolean> profileModify(@AuthenticationPrincipal PrincipalDetails principal,
				MyPageInfoDto mypageInfoDto,
				@RequestParam(name="pfile", required=false) MultipartFile pfile,
				@RequestParam(name="delImg", required=false) Boolean delImg) {
		try {
			Long memberId = principal.getMember().getMemberId();
			mypageService.modifyMyPageInfo(memberId, mypageInfoDto, pfile, delImg);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	@GetMapping("/mypage/schoolSearch")
	public ResponseEntity<List<SchoolDto>> schoolSearch(@RequestParam("name") String name) {
		try {
			return ResponseEntity.ok(mypageService.searchSchool(name));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 문의 등록
	@PostMapping("/service/inquiry/write")
	public ResponseEntity<Long> inquiryReg(@AuthenticationPrincipal PrincipalDetails principal,
			InquiryDto inquiryDto, @RequestParam(name="dfile", required = false) MultipartFile dfile) {
		try {
			inquiryDto.setMemberId(principal.getMember().getMemberId()); // 작성자 = 로그인한 사람
			Long inquiryId = mypageService.regInquiry(inquiryDto, dfile);
			return ResponseEntity.ok(inquiryId);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
}
