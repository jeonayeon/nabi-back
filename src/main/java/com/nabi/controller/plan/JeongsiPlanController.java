package com.nabi.controller.plan;

import java.time.LocalDate;
import java.util.List;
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
import org.springframework.web.multipart.MultipartFile;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.plan.PlanCreditException;
import com.nabi.service.plan.PlanMakeService;
import com.nabi.service.plan.PlanRoadmapService;
import com.nabi.service.plan.PlanService;

/**
 * 정시 플랜: 조회(week, isActive, pastPlan)와 만들기(make ~ confirm)
 * 서비스는 내신과 같이 쓰고, 종류는 PLAN_TYPE으로 넘긴다 (요청 본문의 planType은 쓰지 않는다)
 */
@RestController
public class JeongsiPlanController {

	private static final String PLAN_TYPE = "JEONGSI";

	@Autowired
	private PlanService planService;

	@Autowired
	private PlanMakeService planMakeService;

	@Autowired
	private PlanRoadmapService planRoadmapService;

	/* ---------- 조회 ---------- */

	@GetMapping("/jeongsiPlaner/week")
	public ResponseEntity<Map<String, Object>> week(
			@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		try {
			return ResponseEntity.ok(planService.week(principalDetails.getMember().getMemberId(), PLAN_TYPE, date));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}

	// 월간 보기: date가 속한 달 (응답은 주간과 같고 monthStart/monthEnd가 더 있다)
	@GetMapping("/jeongsiPlaner/month")
	public ResponseEntity<Map<String, Object>> month(
			@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		try {
			return ResponseEntity.ok(planService.month(principalDetails.getMember().getMemberId(), PLAN_TYPE, date));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}

	@GetMapping("/jeongsiPlaner/isActive")
	public ResponseEntity<Boolean> isActive(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		try {
			boolean active = planService.isActive(principalDetails.getMember().getMemberId(), PLAN_TYPE);
			return ResponseEntity.ok(active);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@GetMapping("/jeongsiPlaner/pastPlan")
	public ResponseEntity<List<Map<String, Object>>> pastPlan(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		try {
			return ResponseEntity.ok(planService.pastPlan(principalDetails.getMember().getMemberId(), PLAN_TYPE));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	/* ---------- 만들기 ---------- */

	@GetMapping("/jeongsiPlaner/make")
	public ResponseEntity<List<Map<String, Object>>> jeongsiPlanerMake (@AuthenticationPrincipal PrincipalDetails princpalDetails) {
		try {
			return ResponseEntity.ok(planMakeService.getExamList(princpalDetails.getMember().getMemberId(), PLAN_TYPE));
		}catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	/** 만들기 1단계 "입시 로드맵 목표 반영": 정시 로드맵의 목표 학교 · 과목별 안내 · 지금 모의고사 등급 */
	@GetMapping("/jeongsiPlaner/make/roadmap")
	public ResponseEntity<Map<String, Object>> makeRoadmap(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		try {
			return ResponseEntity.ok(planRoadmapService.goalInfo(principalDetails.getMember().getMemberId(), PLAN_TYPE));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/jeongsiPlaner/fill")
	public ResponseEntity<Map<String, Object>> jeongsiPlanerFill (@RequestBody Map<String, Object> data){
		try {
			return ResponseEntity.ok(planMakeService.fill(data, PLAN_TYPE));
		}catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/jeongsiPlaner/toc")
	public ResponseEntity<Map<String, Object>> jeongsiPlanerToc (@RequestParam("photos") List<MultipartFile> photos,
												            @RequestParam String subject,
												            @RequestParam String bookTitle,
												            @RequestParam String bookType) {
		try {
			return ResponseEntity.ok(planMakeService.toc(photos, subject, bookTitle, bookType));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/jeongsiPlaner/interpret")
	public ResponseEntity<Map<String, Object>> interpret(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planMakeService.interpret(body, PLAN_TYPE));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	// TODO 정시 "입시 로드맵 반영"(목표 등급)과 "약점 분석 반영"을 비율 계산에 넣는 방법은 정의서가 나오면 정한다
	@PostMapping("/jeongsiPlaner/ratio")
	public ResponseEntity<Map<String, Object>> ratio(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planMakeService.ratio(body));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/jeongsiPlaner/needTime")
	public ResponseEntity<Map<String, Object>> needTime(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planMakeService.needTime(body, PLAN_TYPE));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/jeongsiPlaner/plan")
	public ResponseEntity<Map<String, Object>> plan(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planMakeService.plan(body, PLAN_TYPE));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	/** 과목별 플랜의 날짜별 할 일. 본문은 draft와 같다 */
	@PostMapping("/jeongsiPlaner/plan/days")
	public ResponseEntity<Map<String, Object>> planDays(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planMakeService.planDays(body, PLAN_TYPE));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/jeongsiPlaner/draft")
	public ResponseEntity<Map<String, Object>> draft(@RequestBody Map<String, Object> body, @AuthenticationPrincipal PrincipalDetails principalDetails) {
	    try {
	      return ResponseEntity.ok(planMakeService.draft(body, principalDetails.getMember().getMemberId(), PLAN_TYPE));
	    } catch (Exception e) {
	        e.printStackTrace();
	        return ResponseEntity.badRequest().body(null);
	    }
	}

	@PostMapping("/jeongsiPlaner/confirm")
	public ResponseEntity<Map<String, Object>> confirm(@RequestBody Map<String, Object> req, @AuthenticationPrincipal PrincipalDetails principalDetails) {
		try {
			return ResponseEntity.ok(planMakeService.confirm(req, principalDetails.getMember().getMemberId(), PLAN_TYPE));
		} catch(PlanCreditException e) {
			return e.toResponse();
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	/** 할 일 체크/해제: ?studyId=&checked=true|false. 로그인한 사람의 진행 중 플랜 할 일만 바뀐다 */
	@PostMapping("/jeongsiPlaner/check")
	public ResponseEntity<Long> check(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId,
			@RequestParam("checked") boolean checked) {
		try {
			return ResponseEntity.ok(planService.check(principalDetails.getMember().getMemberId(), studyId, checked, PLAN_TYPE));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	/** 플랜 끝내기: ?planId=. 로그인한 사람의 정시 플랜만 끝낸다 */
	@PostMapping("/jeongsiPlaner/end")
	public ResponseEntity<Long> end(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("planId") Long planId) {
		try {
			return ResponseEntity.ok(planService.planEnd(principalDetails.getMember().getMemberId(), planId, PLAN_TYPE));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	/** 할 일 상세: ?studyId=. 로그인한 사람의 할 일만, 끝난 플랜도 볼 수 있다 */
	@GetMapping("/jeongsiPlaner/study/detail")
	public ResponseEntity<Map<String, Object>> todoDetail(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId) {
		try {
			return ResponseEntity.ok(planService.todoDetail(principalDetails.getMember().getMemberId(), studyId, PLAN_TYPE));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	/** 할 일 직접 추가: 본문 {subject, kind, title, studyDate, estMinutes, memo}. 진행 중 플랜에만. 만든 할 일을 돌려준다 */
	@PostMapping("/jeongsiPlaner/study/add")
	public ResponseEntity<Map<String, Object>> addStudy(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planService.addStudy(principalDetails.getMember().getMemberId(), body, PLAN_TYPE));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	/** 할 일 메모 저장: 본문 {studyId, memo}. 진행 중 플랜의 할 일만. 저장한 메모(비우면 null)를 돌려준다 */
	@PostMapping("/jeongsiPlaner/study/memo")
	public ResponseEntity<Map<String, Object>> saveMemo(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Object> body) {
		try {
			Long studyId = Long.valueOf(String.valueOf(body.get("studyId")));
			String memo = body.get("memo") == null ? null : String.valueOf(body.get("memo"));
			String saved = planService.saveMemo(principalDetails.getMember().getMemberId(), studyId, memo, PLAN_TYPE);
			Map<String, Object> result = new java.util.HashMap<>();
			result.put("studyId", studyId);
			result.put("memo", saved);
			return ResponseEntity.ok(result);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

}
