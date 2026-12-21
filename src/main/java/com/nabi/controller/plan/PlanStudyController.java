package com.nabi.controller.plan;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.plan.PlanMakeService;
import com.nabi.service.plan.PlanStudyService;

/**
 * 학습 제안 할 일의 예제 문제 풀기 API (내신·정시 공통).
 * 문제 불러오기 → 제출·채점 → 결과. 플랜 종류는 할 일(study)의 플랜에서 읽는다.
 */
@RestController
public class PlanStudyController {

	@Autowired
	private PlanStudyService planStudyService;

	@Autowired
	private PlanMakeService planMakeService;

	//개념 카드가 아직 없으면 409: 화면이 개념 화면으로 보낸다 (크레딧은 개념 화면에서 확인받고 쓴다)
	//ai제안 예제 5문제: 처음엔 AI로 만들어 저장(약 25초), 다음부터는 저장본. 정답·해설·힌트는 빼고 보낸다
	@PostMapping("/plan/study/problems")
	public ResponseEntity<Map<String, Object>> getProblems(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId) {
		try {
			Long memberId = principalDetails.getMember().getMemberId();
			if (!Boolean.TRUE.equals(planMakeService.conceptState(memberId, studyId).get("made"))) {
				return ResponseEntity.status(HttpStatus.CONFLICT).body(null);
			}
			return ResponseEntity.ok(planStudyService.getProblems(memberId, studyId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	//예제 제출·채점 (body: {"answers":[{"studyProblemId":1,"choice":0}], "elapsedSec":300}) choice null = 모르겠어요
	@PostMapping("/plan/study/submit")
	public ResponseEntity<Map<String, Object>> submit(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId, @RequestBody Map<String, Object> body) {
		try {
			Object sec = body.get("elapsedSec");
			return ResponseEntity.ok(planStudyService.submit(principalDetails.getMember().getMemberId(), studyId,
					(List<Map<String, Object>>) body.get("answers"), sec == null ? null : ((Number) sec).intValue()));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	//예제 결과: 점수·문제별 내 답과 정답·AI 한 줄 진단
	@PostMapping("/plan/study/result")
	public ResponseEntity<Map<String, Object>> getResult(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId) {
		try {
			return ResponseEntity.ok(planStudyService.getResult(principalDetails.getMember().getMemberId(), studyId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	//다시 풀기 화면: 마지막 제출에서 틀린 문제와 힌트(정답은 빼고)
	@PostMapping("/plan/study/retry")
	public ResponseEntity<Map<String, Object>> getRetry(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId) {
		try {
			return ResponseEntity.ok(planStudyService.getRetry(principalDetails.getMember().getMemberId(), studyId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	//다시 풀기 제출 (body: {"answers":[{"studyProblemId":1,"choice":0}], "hintLevels":{"1":2}, "elapsedSec":120})
	@PostMapping("/plan/study/retry/submit")
	public ResponseEntity<Map<String, Object>> submitRetry(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId, @RequestBody Map<String, Object> body) {
		try {
			Object sec = body.get("elapsedSec");
			return ResponseEntity.ok(planStudyService.submitRetry(principalDetails.getMember().getMemberId(), studyId,
					(List<Map<String, Object>>) body.get("answers"), (Map<String, Object>) body.get("hintLevels"),
					sec == null ? null : ((Number) sec).intValue()));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	//문제 화면에서 AI에게 묻기 (body: {"question":"...", "pick":0, "reveal":false, "history":[{"q","a"}]}) reveal이 true(해설을 연 뒤)일 때만 정답을 말한다
	@PostMapping("/plan/study/problem/ask")
	public ResponseEntity<Map<String, Object>> askProblem(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId, @RequestParam("studyProblemId") Long studyProblemId,
			@RequestBody Map<String, Object> body) {
		try {
			Object q = body.get("question");
			Object pick = body.get("pick");
			return ResponseEntity.ok(planStudyService.askProblem(principalDetails.getMember().getMemberId(), studyId, studyProblemId,
					q == null ? null : String.valueOf(q), pick == null ? null : ((Number) pick).intValue(),
					Boolean.TRUE.equals(body.get("reveal")), body.get("history")));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	//해설 화면: 문제마다 정답·풀이와 처음 답·마지막 답
	@PostMapping("/plan/study/review")
	public ResponseEntity<Map<String, Object>> getReview(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId) {
		try {
			return ResponseEntity.ok(planStudyService.getReview(principalDetails.getMember().getMemberId(), studyId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}

	//학습 마치기: 처음 풀기에서 맞히지 못한 예제를 오답노트에 넣는다 (이미 넣은 문제는 상태만 맞춤) → {"saved":n, "updated":n}
	@PostMapping("/plan/study/wrongNote")
	public ResponseEntity<Map<String, Object>> saveWrongNotes(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestParam("studyId") Long studyId) {
		try {
			return ResponseEntity.ok(planStudyService.saveWrongNotes(principalDetails.getMember().getMemberId(), studyId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
}
