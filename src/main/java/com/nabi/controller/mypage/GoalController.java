package com.nabi.controller.mypage;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.GoalDto;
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
	
	// 목표 불러오기
	@GetMapping("/mypage/goal")
	public ResponseEntity<GoalDto> getGoal(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(goalService.getGoal(memberId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 목표 저장 - 칩 + 목표 학교 목록 통째로
	@PostMapping("/mypage/goal/save")
	public ResponseEntity<Boolean> saveGoal(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody GoalDto goalDto) {
		try {
			Long memberId = principal.getMember().getMemberId();
			goalService.saveGoal(memberId, goalDto);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	// [목표 별] 추가: 상담 판정 표의 별 버튼 - body {univ, major}
	//   목표에 넣었으면 true, 뺐으면 false (화면은 이 값으로 별을 채우거나 비움)
	@PostMapping("/mypage/goal/univ/toggle")
	public ResponseEntity<Object> toggleUniv(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody java.util.Map<String, String> body) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(goalService.toggleUniv(memberId, body.get("univ"), body.get("major")));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}
	
}

// dto가 string이라 JSON 배열을 글자로 감싸서 보내야함 → 그래서 \" 가 붙음
// 프론트 - JSON.stringify(배열)로 만들면 됨
/*
{
  "tracks": "[\"GYOGWA\",\"JONGHAP\"]",
  "fields": "[\"NATURAL\",\"ENGINEERING\"]",
  "univ": "[{\"univ\":\"한양대학교\",\"major\":\"컴퓨터소프트웨어학부\"},{\"univ\":null,\"major\":\"데이터사이언스학과\"}]"
}
*/


