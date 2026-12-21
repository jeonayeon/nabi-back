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
import com.nabi.service.plan.PlanJokboService;
import com.nabi.service.plan.PlanMakeService;
import com.nabi.service.plan.PlanRoadmapService;
import com.nabi.service.plan.PlanService;

@RestController
public class NaesinPlanController {
	
	@Autowired
	private PlanService planService;
	
	@Autowired
	private PlanMakeService planMakeService;
	
	@Autowired
	private PlanJokboService planJokboService;

	@Autowired
	private PlanRoadmapService planRoadmapService;
	
	@GetMapping("/naesinPlaner/week")
	public ResponseEntity<Map<String, Object>> week(
			@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("type") String type,
			@RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		try {
			return ResponseEntity.ok(planService.week(principalDetails.getMember().getMemberId(), type, date));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build(); 
		}
	}
	
	// 월간 보기: date가 속한 달 (응답은 주간과 같고 monthStart/monthEnd가 더 있다)
	@GetMapping("/naesinPlaner/month")
	public ResponseEntity<Map<String, Object>> month(
			@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		try {
			return ResponseEntity.ok(planService.month(principalDetails.getMember().getMemberId(), "NAESIN", date));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}

	@GetMapping("/naesinPlaner/isActive")
	public ResponseEntity<Boolean> isActive(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("type") String type) {
		try {
			boolean active = planService.isActive(principalDetails.getMember().getMemberId(), type);
			return ResponseEntity.ok(active);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@GetMapping("/naesinPlaner/pastPlan")
	public ResponseEntity<List<Map<String, Object>>> pastPlan(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("type") String type) {
		try {
			return ResponseEntity.ok(planService.pastPlan(principalDetails.getMember().getMemberId(), type));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/naesinPlaner/end")
	public ResponseEntity<Long> end (@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("planId") Long planId,
			@RequestParam("type") String type) {
		System.out.println("end"+planId+" "+type);
		try {
			return ResponseEntity.ok(planService.planEnd(principalDetails.getMember().getMemberId(), planId, type));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	/** 할 일 체크/해제: ?studyId=&checked=true|false. 로그인한 사람의 진행 중 플랜 할 일만 바뀐다 */
	@PostMapping("/naesinPlaner/check")
	public ResponseEntity<Long> check(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId,
			@RequestParam("checked") boolean checked) {
		try {
			return ResponseEntity.ok(planService.check(principalDetails.getMember().getMemberId(), studyId, checked, "NAESIN"));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@GetMapping("/naesinPlaner/make")
	public ResponseEntity<List<Map<String, Object>>> naesinPlanerMake (@AuthenticationPrincipal PrincipalDetails princpalDetails) {
		try {
			return ResponseEntity.ok(planMakeService.getExamList(princpalDetails.getMember().getMemberId()));
		}catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	/** 만들기 1단계에서 고르는 내 족보 (구매했거나 내가 올린 우리 학교 · 같은 학년 수학 족보) */
	@GetMapping("/naesinPlaner/make/jokbo")
	public ResponseEntity<List<Map<String, Object>>> makeJokbo(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		try {
			return ResponseEntity.ok(planJokboService.choices(principalDetails.getMember().getMemberId()));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	/** 만들기 1단계 "입시 로드맵 목표 반영": 수시 로드맵의 목표 학교 · 과목별 안내 · 지금 내신 등급 */
	@GetMapping("/naesinPlaner/make/roadmap")
	public ResponseEntity<Map<String, Object>> makeRoadmap(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		try {
			return ResponseEntity.ok(planRoadmapService.goalInfo(principalDetails.getMember().getMemberId(), "NAESIN"));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/naesinPlaner/fill")
	public ResponseEntity<Map<String, Object>> naesinPlanerFill (@RequestBody Map<String, Object> data){
		try {
			return ResponseEntity.ok(planMakeService.fill(data));
		}catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/naesinPlaner/toc")
	public ResponseEntity<Map<String, Object>> naesinPlanerToc (@RequestParam("photos") List<MultipartFile> photos,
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
	
	@PostMapping("/naesinPlaner/interpret")
	public ResponseEntity<Map<String, Object>> interpret(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planMakeService.interpret(body));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	    
	}
	
	@PostMapping("/naesinPlaner/ratio")
	public ResponseEntity<Map<String, Object>> ratio(@RequestBody Map<String, Object> body) {
	    try {
	        return ResponseEntity.ok(planMakeService.ratio(body));
	    } catch(Exception e) {
	        e.printStackTrace();
	        return ResponseEntity.badRequest().body(null);
	    }
	}
	
	@PostMapping("/naesinPlaner/needTime")
	public ResponseEntity<Map<String, Object>> needTime(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planMakeService.needTime(body, "NAESIN"));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/naesinPlaner/plan")
	public ResponseEntity<Map<String, Object>> plan(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planMakeService.plan(body));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}	
	
	/** 과목별 플랜의 날짜별 할 일. 본문은 draft와 같다 */
	@PostMapping("/naesinPlaner/plan/days")
	public ResponseEntity<Map<String, Object>> planDays(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planMakeService.planDays(body, "NAESIN"));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/naesinPlaner/draft")
	public ResponseEntity<Map<String, Object>> draft(@RequestBody Map<String, Object> body, @AuthenticationPrincipal PrincipalDetails principalDetails) {
	    try {
	      return ResponseEntity.ok(planMakeService.draft(body, principalDetails.getMember().getMemberId(), "NAESIN")
	    );

	    } catch (Exception e) {
	        e.printStackTrace();
	        return ResponseEntity.badRequest().body(null);
	    }
	}
	
	@PostMapping("/naesinPlaner/confirm")
	public ResponseEntity<Map<String, Object>> confirm(@RequestBody Map<String, Object> req, @AuthenticationPrincipal PrincipalDetails principalDetails) {
		try {
			// 종류를 넘기는 confirm을 불러야 @Transactional이 걸린다 (인터페이스의 default 메서드를 거치면 걸리지 않는다)
			return ResponseEntity.ok(planMakeService.confirm(req, principalDetails.getMember().getMemberId(), "NAESIN"));
		} catch(PlanCreditException e) {
			return e.toResponse();
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@GetMapping("/naesinPlaner/study/detail")
	public ResponseEntity<Map<String, Object>> todoDetail(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId) {
		try {
			return ResponseEntity.ok(planService.todoDetail(principalDetails.getMember().getMemberId(), studyId, "NAESIN"));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/naesinPlaner/study/add")
	public ResponseEntity<Map<String, Object>> addStudy(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(planService.addStudy(principalDetails.getMember().getMemberId(), body, "NAESIN"));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	@PostMapping("/naesinPlaner/study/memo")
	public ResponseEntity<Map<String, Object>> saveMemo(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Object> body) {
		try {
			Long studyId = Long.valueOf(String.valueOf(body.get("studyId")));
			String memo = body.get("memo") == null ? null : String.valueOf(body.get("memo"));
			String saved = planService.saveMemo(principalDetails.getMember().getMemberId(), studyId, memo, "NAESIN");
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
