package com.nabi.controller.mypage;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.MockScoreAreaDto;
import com.nabi.dto.MockScoreDto;
import com.nabi.dto.SchoolScoreDto;
import com.nabi.dto.SchoolScoreSubjectDto;
import com.nabi.service.aiLog.AiLogService;
import com.nabi.service.mypage.ScoreService;

@RestController
public class ScoreController {
	
	@Autowired
	private ScoreService scoreService;
	@Value("${gradeAiURL}")
	private String gradeAiURL; // 파이썬 서버 주소
	@Autowired
	private AiLogService aiLogService; // LLM 부르고 ai_call_log 기록
	
	
	// 내신 성적 등록
	@PostMapping("/mypage/score/naesin/write")
	public ResponseEntity<Long> naesinWrite(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody List<SchoolScoreSubjectDto> subjects) {
		
		try {
			Long memberId = principal.getMember().getMemberId();
			Long scoreId = scoreService.regNaesin(memberId, subjects);
			return ResponseEntity.ok(scoreId);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 모고 수능 성적 등록
	@PostMapping("/mypage/score/mock/write")
	public ResponseEntity<Long> mockWrite(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody List<MockScoreAreaDto> areas) {
		
		try {
			Long memberId = principal.getMember().getMemberId();
			Long mockId = scoreService.regMock(memberId, areas);
			return ResponseEntity.ok(mockId);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 성적표 파일 인식
	@PostMapping("/mypage/score/parse")
	public ResponseEntity<Map<String, Object>> scoreParse(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam("file") MultipartFile file,
			@RequestParam(name="type", defaultValue = "NAESIN") String type) {
		
		try {
			// 1. 파일 부분 - 파일 이름 + 종류(image/png, application/pdf) 같이 보내기
			HttpHeaders fileHeaders = new HttpHeaders();
			fileHeaders.setContentType(MediaType.parseMediaType(file.getContentType()));
			ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
				@Override
				public String getFilename() {
					return file.getOriginalFilename();
				}
			};
			
			// 2. 파이썬에 보낼 내용(multipart)
			MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
			body.add("file", new HttpEntity<>(resource, fileHeaders));
			body.add("type", type);
			
			HttpHeaders headers = new HttpHeaders();
			headers.setContentType(MediaType.MULTIPART_FORM_DATA);
			
			// 3. 파이썬 호출 → 결과 JSON 그대로 돌려주기 (사용량은 ai_call_log에 기록)
			Map<String, Object> result = aiLogService.post(
					principal.getMember().getMemberId(), "AI_RECOGNITION", // 성적 파일 인식
					gradeAiURL + "/grade/parse",
					new HttpEntity<>(body, headers));
					
			return ResponseEntity.ok(result);		
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 내신+정시 성적 목록 가져오기
	@GetMapping("/mypage/score/naesin/list")
	public ResponseEntity<List<SchoolScoreDto>> getNaesinList(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(scoreService.getNaesinList(memberId)); // 찾은 사람의 성적을 돌려줌
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	@GetMapping("/mypage/score/mock/list")
	public ResponseEntity<List<MockScoreDto>> getMockList(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(scoreService.getMockList(memberId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		} 
	}
	
	// 성적 평균 불러오기
	@GetMapping("/mypage/score/naesin/avg")
	public ResponseEntity<Double> naesinTotalAvg(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(scoreService.naesinTotalAvg(memberId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 국영수 과목별 평균 (성적 관리 화면 세 번째 카드)
	@GetMapping("/mypage/score/subject/avg")
	public ResponseEntity<Map<String, Object>> subjectAvg(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(scoreService.subjectAvg(memberId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}

	// 내신 상세
	@GetMapping("/mypage/score/naesin/{scoreId}")
	public ResponseEntity<List<SchoolScoreSubjectDto>> getNaesinDetail(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long scoreId) {
		
		try {
			Long memerId = principal.getMember().getMemberId();
			return ResponseEntity.ok(scoreService.getNaesinDetail(memerId, scoreId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 정시 상세
	@GetMapping("/mypage/score/mock/{mockId}")
	public ResponseEntity<List<MockScoreAreaDto>> getMockDetail(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long mockId) {
		
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(scoreService.getMockDetail(memberId, mockId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 내신 학기 학년 수정
	@PostMapping("/mypage/score/naesin/modify/{scoreId}")
	public ResponseEntity<Boolean> naesinModify(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long scoreId, @RequestBody SchoolScoreDto schoolScoreDto) {
		
		try {
			Long memberId = principal.getMember().getMemberId();
			scoreService.modifyNaesin(scoreId, memberId, schoolScoreDto);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	// 내신 성적 수정 추가
	@PostMapping("/mypage/score/naesin/subject/write")
	public ResponseEntity<Boolean> naesinSubjectWrite(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody SchoolScoreSubjectDto subjectDto) {		
		try {
			Long memberId = principal.getMember().getMemberId();
			scoreService.regNaesinSubject(memberId, subjectDto);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	// 내신 성적 수정
	@PostMapping("/mypage/score/naesin/subject/modify/{subjectScoreId}")
	public ResponseEntity<Boolean> naesinSubjectModify(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long subjectScoreId, @RequestBody SchoolScoreSubjectDto subjectDto) {		
		try {
			Long memberId = principal.getMember().getMemberId();
			scoreService.modifyNaesinSubject(subjectScoreId, memberId, subjectDto);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	// 내신 삭제
	@PostMapping("/mypage/score/naesin/delete/{scoreId}")
	public ResponseEntity<Boolean> naesinDelete(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long scoreId) {		
		try {
			Long memberId = principal.getMember().getMemberId();
			scoreService.deleteNaesin(scoreId, memberId);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	// 내신 성적 삭제
	@PostMapping("/mypage/score/naesin/subject/delete/{subjectScoreId}")
	public ResponseEntity<Boolean> naesinSubjectDelete(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long subjectScoreId) {		
		try {
			Long memberId = principal.getMember().getMemberId();
			scoreService.delteNaesinSubject(subjectScoreId, memberId);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}	
	
	
	// 정시 정보 수정
	@PostMapping("/mypage/score/mock/modify/{mockId}")
	public ResponseEntity<Boolean> mockModify(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long mockId, @RequestBody MockScoreDto mockScoreDto) {		
		try {
			Long memberId = principal.getMember().getMemberId();
			scoreService.modifyMock(mockId, memberId, mockScoreDto);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	// 정시 영역 수정 추가
	@PostMapping("/mypage/score/mock/area/write")
	public ResponseEntity<Boolean> mockAreaDelete(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody MockScoreAreaDto areaDto) {		
		try {
			Long memberId = principal.getMember().getMemberId();
			scoreService.regMockSubject(memberId, areaDto);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	// 정시 성적 수정
	@PostMapping("/mypage/score/mock/area/modify/{areaScoreId}")
	public ResponseEntity<Boolean> mockAreaModify(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long areaScoreId, @RequestBody MockScoreAreaDto areaDto) {		
		try {
			Long memberId = principal.getMember().getMemberId();
			scoreService.modifyMockSubject(areaScoreId, memberId, areaDto);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	// 정시 삭제
	@PostMapping("/mypage/score/mock/delete/{mockId}")
	public ResponseEntity<Boolean> mockDelete(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long mockId) {		
		try {
			Long memberId = principal.getMember().getMemberId();
			scoreService.deleteMock(mockId, memberId);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	// 정시 영역 삭제	
	@PostMapping("/mypage/score/mock/area/delete/{areaScoreId}")
	public ResponseEntity<Boolean> mockAreaDelete(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long areaScoreId) {		
		try {
			Long memberId = principal.getMember().getMemberId();
			scoreService.delteMockSubject(areaScoreId, memberId);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
}
