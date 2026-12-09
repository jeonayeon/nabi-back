package com.nabi.controller.mypage;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.service.mypage.GoalService;

@RestController
public class GoalController {
	
	@Autowired
	private GoalService goalService;
	
	// 학교 검색 - /mypage/goal/univ?keyword=한양%major=컴퓨터 (major은 선택)
	@GetMapping("/mypage/goal/univ")
	public ResponseEntity<List<String>> searchUniv(
			@RequestParam(name="keyword", required = false) String keyword,
			@RequestParam(name="major", required = false) String major) {
		try {
			return ResponseEntity.ok(goalService.searchUniv(keyword, major));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 학과 검색 - /mypage/goal/major?keyword=컴퓨터&univ=한양대학교 (univ는 선택)
	@GetMapping("/mypage/goal/major")
	public ResponseEntity<List<String>> searchMajor(
			@RequestParam(name="keyword", required = false) String keyword,
			@RequestParam(name="univ", required = false) String univ) {
		try {
			return ResponseEntity.ok(goalService.searchMajor(keyword, univ));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	
	
	
}
