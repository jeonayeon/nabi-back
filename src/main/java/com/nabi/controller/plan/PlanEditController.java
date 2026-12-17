package com.nabi.controller.plan;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.plan.PlanEditService;

/**
 * 플랜 수정하기 API. 정시는 /jeongsiPlaner/... 로 같다
 * GET  /naesinPlaner/modify/suggestions  플랜에 넣을 수 있는 제안 목록
 * POST /naesinPlaner/modify/todo         할 일 · 학습 제안 탭 [저장하기] (모두 저장하거나 모두 취소)
 * GET  /naesinPlaner/modify/structure            플랜 구조 탭의 지금 값 (시간 · 쉬는 날 · 비율)
 * POST /naesinPlaner/modify/structure/preview    바뀌는 내용 미리 보기 (저장하지 않는다)
 * POST /naesinPlaner/modify/structure            확인 화면 [확정하기]. 할 일 탭에서 고친 것도 함께 저장한다
 * POST /naesinPlaner/modify/situation            상황 버튼 네 개의 목록과 계산 (저장하지 않는다)
 * 실패하면 400과 {message}
 */
@RestController
public class PlanEditController {

	@Autowired
	private PlanEditService planEditService;

	@GetMapping("/naesinPlaner/modify/suggestions")
	public ResponseEntity<Map<String, Object>> naesinSuggestions(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		return call(() -> planEditService.suggestions(principalDetails.getMember().getMemberId(), "NAESIN"));
	}

	@GetMapping("/jeongsiPlaner/modify/suggestions")
	public ResponseEntity<Map<String, Object>> jeongsiSuggestions(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		return call(() -> planEditService.suggestions(principalDetails.getMember().getMemberId(), "JEONGSI"));
	}

	@PostMapping("/naesinPlaner/modify/todo")
	public ResponseEntity<Map<String, Object>> naesinSave(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Object> body) {
		return call(() -> planEditService.save(principalDetails.getMember().getMemberId(), "NAESIN", body));
	}

	@PostMapping("/jeongsiPlaner/modify/todo")
	public ResponseEntity<Map<String, Object>> jeongsiSave(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Object> body) {
		return call(() -> planEditService.save(principalDetails.getMember().getMemberId(), "JEONGSI", body));
	}

	@GetMapping("/naesinPlaner/modify/structure")
	public ResponseEntity<Map<String, Object>> naesinStructure(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		return call(() -> planEditService.structure(principalDetails.getMember().getMemberId(), "NAESIN"));
	}

	@PostMapping("/naesinPlaner/modify/structure/preview")
	public ResponseEntity<Map<String, Object>> naesinStructurePreview(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Object> body) {
		return call(() -> planEditService.previewStructure(principalDetails.getMember().getMemberId(), "NAESIN", body));
	}

	@PostMapping("/naesinPlaner/modify/structure")
	public ResponseEntity<Map<String, Object>> naesinStructureSave(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Object> body) {
		return call(() -> planEditService.saveStructure(principalDetails.getMember().getMemberId(), "NAESIN", body));
	}

	@GetMapping("/jeongsiPlaner/modify/structure")
	public ResponseEntity<Map<String, Object>> jeongsiStructure(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		return call(() -> planEditService.structure(principalDetails.getMember().getMemberId(), "JEONGSI"));
	}

	@PostMapping("/jeongsiPlaner/modify/structure/preview")
	public ResponseEntity<Map<String, Object>> jeongsiStructurePreview(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Object> body) {
		return call(() -> planEditService.previewStructure(principalDetails.getMember().getMemberId(), "JEONGSI", body));
	}

	@PostMapping("/jeongsiPlaner/modify/structure")
	public ResponseEntity<Map<String, Object>> jeongsiStructureSave(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Object> body) {
		return call(() -> planEditService.saveStructure(principalDetails.getMember().getMemberId(), "JEONGSI", body));
	}

	@PostMapping("/naesinPlaner/modify/situation")
	public ResponseEntity<Map<String, Object>> naesinSituation(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Object> body) {
		return call(() -> planEditService.situation(principalDetails.getMember().getMemberId(), "NAESIN", body));
	}

	@PostMapping("/jeongsiPlaner/modify/situation")
	public ResponseEntity<Map<String, Object>> jeongsiSituation(@AuthenticationPrincipal PrincipalDetails principalDetails,
			@RequestBody Map<String, Object> body) {
		return call(() -> planEditService.situation(principalDetails.getMember().getMemberId(), "JEONGSI", body));
	}

	private interface Call {
		Map<String, Object> run() throws Exception;
	}

	private static ResponseEntity<Map<String, Object>> call(Call c) {
		try {
			return ResponseEntity.ok(c.run());
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(Map.of("message", e.getMessage() == null ? "요청을 처리하지 못했어요" : e.getMessage()));
		}
	}
}
