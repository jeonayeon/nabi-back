package com.nabi.controller.plan;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.plan.PlanCreditException;
import com.nabi.service.plan.PlanCreditService;
import com.nabi.service.plan.PlanMakeService;
import com.nabi.service.plan.PlanMembershipService;
import com.nabi.service.plan.PlanStudyService;

/**
 * 내신·정시 공통 플래너 API.
 * 플랜 종류는 요청으로 받지 않고 할 일(study)의 플랜에서 읽는다.
 */
@RestController
public class PlanController {

	@Autowired
	private PlanMakeService planMakeService;
	
	@Autowired
	private PlanStudyService planStudyService;

	@Autowired
	private PlanMembershipService planMembershipService;

	@Autowired
	private PlanCreditService planCreditService;

	//플래너 입구에서 프리미엄 멤버십 확인: {"premium": true/false, "endAt": 끝나는 시간}
	@GetMapping("/plan/membership")
	public ResponseEntity<Map<String, Object>> membership(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		return ResponseEntity.ok(planMembershipService.info(principalDetails.getMember().getMemberId()));
	}

	//플래너 크레딧: {"remaining": 보유, "planSaveCost": 플랜 저장, "suggestCost": 제안 하나}
	@GetMapping("/plan/credit")
	public ResponseEntity<Map<String, Object>> credit(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		return ResponseEntity.ok(planCreditService.info(principalDetails.getMember().getMemberId()));
	}

	//ai제안 개념 화면에 들어올 때: 카드가 이미 있는지. 없으면 화면이 크레딧을 확인받고 아래 주소를 부른다
	@GetMapping("/plan/study/concept/state")
	public ResponseEntity<Map<String, Object>> conceptState(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId) {
		try {
			return ResponseEntity.ok(planMakeService.conceptState(principalDetails.getMember().getMemberId(), studyId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	//ai제안 개념 만들기: 저장된 카드가 있으면 그대로, 없으면 크레딧을 받고 AI로 만들어 저장한다. 응답의 planType으로 화면 테마를 고른다
	@PostMapping("/plan/study/concept")
	public ResponseEntity<Map<String, Object>> makeConcept(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId) {
		try {
			return ResponseEntity.ok(planMakeService.makeConcept(principalDetails.getMember().getMemberId(), studyId));
		} catch (PlanCreditException e) {
			return e.toResponse();
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// 예제 문제 API(만들기·불러오기, 제출·채점·결과)는 PlanStudyController에 있다

	//ai제안 개념 화면에서 직접 쓴 질문에 답하기 (body: {"question": "...", "history": [{"q","a"}] 화면의 최근 대화})
	@PostMapping("/plan/study/concept/ask")
	public ResponseEntity<Map<String, Object>> askConcept(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId, @RequestBody Map<String, Object> body) {
		try {
			Object q = body.get("question");
			return ResponseEntity.ok(planMakeService.askConcept(principalDetails.getMember().getMemberId(), studyId,
					q == null ? null : String.valueOf(q), body.get("history")));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/plan/study/change/day")
	public ResponseEntity<Void> changeDay(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId,
			@RequestParam("day") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day){
		try {
			planStudyService.changeStudyDay(principalDetails.getMember().getMemberId(), studyId, day);
			return ResponseEntity.ok().build();
		}catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/plan/study/isActive/false")
	public ResponseEntity<Void> isActiveFalse(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId){
		try {
			planStudyService.deleteStudy(principalDetails.getMember().getMemberId(), studyId);
			return ResponseEntity.ok().build();
		}catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
}
