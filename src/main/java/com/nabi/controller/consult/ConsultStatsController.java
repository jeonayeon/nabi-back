package com.nabi.controller.consult;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Required;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.AdmissionResultDto;
import com.nabi.service.consult.ConsultStatsService;

@RestController
public class ConsultStatsController {
	
	@Autowired
	private ConsultStatsService consultStatsService;
	
	
	// 합격 결과 등록
	@PostMapping("/consult/result/reg")
	public ResponseEntity<Object> resultReg(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestPart("results") List<AdmissionResultDto> results,
			@RequestPart("files") List<MultipartFile> files,
			Boolean agree) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultStatsService.regResult(memberId, results, files, agree));
		} catch(Exception e) {
			e.printStackTrace();
			// "학교마다 캡처가..." 그대로 화면에
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}
	
	// 합격 결과 목록
	@GetMapping("/consult/result/list")
	public ResponseEntity<Object> resultList(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultStatsService.resultList(memberId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	} 
	
	// 합격 결과 캡처 보기
	@GetMapping("/consult/result/capture/{proofId}")
	public ResponseEntity<Resource> resultCapture(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("proofId") Long proofId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			File file= consultStatsService.captureFile(memberId, proofId);
			
			// 이미지인지 pdf인지 알려줌 - 못 알아내면 확장자로 정함 (pdf 아니면 이미지)
			String type = Files.probeContentType(file.toPath());
			if(type == null) {
				type = file.getName().toLowerCase().endsWith(".pdf") ? "application/pdf" : "image/jpeg";
			}
			return ResponseEntity.ok()
					.contentType(MediaType.parseMediaType(type))
					.body(new FileSystemResource(file));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	} 
	
	// 결과 수정
	@PostMapping("/consult/result/modify/{proofId}")
	public ResponseEntity<Boolean> modofyResult(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("proofId") Long proofId,
			@RequestPart("result") AdmissionResultDto result,
			@RequestPart(name="file", required = false) MultipartFile file) {
		try {
			Long memberId = principal.getMember().getMemberId();
			consultStatsService.modResult(memberId, proofId, result, file);
			return ResponseEntity.ok().build();
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(true);
		}
	} 	
	
	// 결과 삭제
	@PostMapping("/consult/result/delete/{proofId}")
	public ResponseEntity<Boolean> deleteResult(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("proofId") Long proofId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			consultStatsService.delResult(memberId, proofId);
			return ResponseEntity.ok().build();
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	} 	
	
	// 비슷한 성적대 통계 - grade는 프론트에서 받아 온 내 성적
	@GetMapping("/consult/stats")
	public ResponseEntity<Object> statsInfo(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam("period") String period,
			@RequestParam(name="admType", required = false) String admType,
			@RequestParam(name="track", required = false) String track,
			@RequestParam(name="grade", required = false) Double grade) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultStatsService.statsInfo(memberId, period, admType, track, grade));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	} 	
	
	// 학과 합격자 학기별 내신 변화 (수시)
	@GetMapping("/consult/stats/trend")
	public ResponseEntity<Object> statsTrend(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam("admType") String admType,
			@RequestParam("univName") String univName,
			@RequestParam("majorName") String majorName) {
		try {
			Long memberId = principal.getMember().getMemberId();
			// 서비스 순서 그대로: 대학 → 학과 → 전형
			return ResponseEntity.ok(consultStatsService.statsTrend(memberId, univName, majorName, admType));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}		
	
	// [통계 상세] 추가: 표에서 고른 학과 · 전형 합격자와 나 비교 (과목군 · 선택과목 · 학생부)
	@GetMapping("/consult/stats/detail")
	public ResponseEntity<Object> statsDetail(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam("period") String period,
			@RequestParam("univName") String univName,
			@RequestParam("majorName") String majorName,
			@RequestParam(name="admType", required = false) String admType) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultStatsService.statsDetail(memberId, period, univName, majorName, admType));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}

	// [통계 상세] 추가: 학과 합격자 학생부 키워드 (AI로 뽑아 record_keyword에 저장해 둔 것) + 내 키워드
	@GetMapping("/consult/stats/keywords")
	public ResponseEntity<Object> statsKeywords(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam("univName") String univName,
			@RequestParam("majorName") String majorName,
			@RequestParam(name="admType", required = false) String admType) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultStatsService.statsKeywords(memberId, univName, majorName, admType));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}

	// [통계 상세] 추가: 위 비교를 AI가 해석 - body: {period, univName, majorName, admType}
	@PostMapping("/consult/stats/comment")
	public ResponseEntity<Object> statsComment(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody Map<String, String> body) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultStatsService.statsComment(memberId, body.get("period"),
					body.get("univName"), body.get("majorName"), body.get("admType")));
		} catch(Exception e) {
			e.printStackTrace();
			// "합격자가 아직 적어서..." 그대로 화면에
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}

	// 통계 화면 처음 기준 (목표 화면 값)
	@GetMapping("/consult/stats/goal")
	public ResponseEntity<Object> statsGoal(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(consultStatsService.statsGoal(memberId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	} 	
	
	
}
