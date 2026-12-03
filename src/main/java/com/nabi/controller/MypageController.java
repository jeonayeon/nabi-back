package com.nabi.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.mypage.MyPageInfoDto;
import com.nabi.service.MypageService;

@RestController
public class MypageController {
	
	@Autowired
	private MypageService mypageService;
	
	
	@GetMapping("/mypage/myprofile")
	public ResponseEntity<MyPageInfoDto> myprofile() {
		try {
			Long memberId = 1L;
			return ResponseEntity.ok(mypageService.mypageInfo(memberId));
 		} catch(Exception e) {
 			e.printStackTrace();
 			return ResponseEntity.badRequest().build();
 		}
	}
}
