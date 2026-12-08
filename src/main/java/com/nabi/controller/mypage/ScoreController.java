package com.nabi.controller.mypage;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.http.HttpHeaders;
import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.MockScoreAreaDto;
import com.nabi.dto.MockScoreDto;
import com.nabi.dto.SchoolScoreDto;
import com.nabi.dto.SchoolScoreSubjectDto;
import com.nabi.service.mypage.ScoreService;

@RestController
public class ScoreController {
	
	@Autowired
	private ScoreService scoreService;
	@Value("${gradeAiURL}")
	private String gradeAiURL; // 파이썬 서버 주소
	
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
			
			// 3. 파이썬 호출 → 결과 JSON 그대로 돌려주기
			RestTemplate restTemplate = new RestTemplate();
			Map<String, Object> result = restTemplate.postForObject(
					gradeAiURL + "/grade/parse",
					new HttpEntity<>(body, headers),
					Map.class);
					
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
	
	
	
}
