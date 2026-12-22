package com.nabi.controller.mypage;

import java.util.ArrayList;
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
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.RecordFileDto;
import com.nabi.dto.RecordItemDto;
import com.nabi.service.aiLog.AiLogService;
import com.nabi.service.mypage.RecordService;

@RestController // 화면(HTML)이 아니라 데이터(JSON)를 돌려주는 컨트롤러
public class RecordController {
	
	@Value("${gradeAiURL}")
	private String gradeAiURL; // 파이썬 서버 주소
	@Autowired
	private RecordService recordService;
	@Autowired
	private AiLogService aiLogService; // LLM 부르고 ai_call_log 기록
	
	// 원래 방식: AI가 PDF를 "보고 받아 적기"
	// PDF → AI가 페이지를 그림처럼 봄 → 원문을 다시 타이핑 → JSON → 출력 토큰多, 비싸고 느림, 없는 문장 만들고 순서 바꾸고 문장 뺄 수도 있음
	
	// 바꾼 방식 : 글자는 복사, AI는 구간만 표시 → 복사는 토큰X, pypdf 라이브러리가 있음
	// PDF → 파이썬(pypdf)이 글자를 그대로 복사 → 줄마다 번호 붙임
	// → AI "5~6번 줄은 고1 동아리" 같은 줄 번호만 알려줌→ 파이썬이 그 줄 원본에서 잘라 붙임
	// 형광펜으로 "여기부터 여기까지가 동아리"라고 표시만 하는 것
	
	
	// 학생부 파일 인식 - 처음 올리기 + 새 파일 바꾸기
	// 흐름: PDF 받기 → 파이썬에 넘겨서 항목 나누기 → 받은 항목 저장 → 저장 개수 돌려줌
	@PostMapping("/mypage/record/upload")
	public ResponseEntity<Integer> recordUpload(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam("file") MultipartFile file) {
		try {
			// 1. 형식 확인 - PDF 1개
			if(file == null || file.isEmpty()) throw new Exception("파일 없음");
			if(!"application/pdf".equals(file.getContentType())) throw new Exception("PDF만 가능: " + file.getContentType());
			
			// 2. 파이썬에 보낼 파일
			MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
			HttpHeaders fheaders = new HttpHeaders();
			// 파일 종류 그대로
			fheaders.setContentType(MediaType.APPLICATION_PDF);
			ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
				@Override
				public String getFilename() {
					return file.getOriginalFilename();
				}
			};
			
			body.add("file", new HttpEntity<>(resource, fheaders));
			HttpHeaders headers = new HttpHeaders();
			headers.setContentType(MediaType.MULTIPART_FORM_DATA);
			
			// 3. 파이썬 호출 → {"items": [...]} 또는 {"error": "..."}
			RestTemplate restTemplate = new RestTemplate();
			Map<String, Object> result = aiLogService.post(
					principal.getMember().getMemberId(), "AI_RECOGNITION", // 학생부 PDF 인식
					gradeAiURL + "/record/parse",
					new HttpEntity<>(body, headers));
			
			// [학생부 인식 오류] 추가: 파이썬이 {"error": "..."}를 돌려주면 items가 없어서 아래에서 NPE 났음 → 이유를 남기고 실패 처리
			if(result == null || !(result.get("items") instanceof List)) {
				throw new Exception("학생부 인식 실패: " + (result == null ? "응답 없음" : result.get("error")));
			}

			// 4. json 항목 → RecordItemDto 목록으로 변경
			List<RecordItemDto> items = new ArrayList<>();
			for(Map<String, Object> m : (List<Map<String, Object>>) result.get("items")) {
				items.add(RecordItemDto.builder()
						.tab((String) m.get("tab"))
						.area((String) m.get("area"))
						.title((String) m.get("title"))
						.gradePeriod((String) m.get("gradePeriod"))
						.originText((String) m.get("originText"))
						.build());
			}
			// 5. 저장
			String fileName = file.getOriginalFilename();
			int count = recordService.regRecordFile(
					principal.getMember().getMemberId(), fileName, items);
			return ResponseEntity.ok(count); // 저장된 항목 개수
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	
	// 전체 항목 불러오기
	@GetMapping("/mypage/record/list")
	public ResponseEntity<List<RecordItemDto>> getRecordList(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(recordService.getRecordList(memberId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 파일 정보 불러오기 - 없으면 빈 응답
	@GetMapping("/mypage/record/file")
	public ResponseEntity<RecordFileDto> getRecordFile(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(recordService.getRecordFile(memberId));			
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 항목 직접 추가
	@PostMapping("/mypage/record/item/write")
	public ResponseEntity<Long> reocrdItemWrite(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestBody RecordItemDto itemDto) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(recordService.regRecordItem(memberId, itemDto));			
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 항목 수정
	@PostMapping("/mypage/record/item/modify/{itemId}")
	public ResponseEntity<Boolean> reocrdItemModify(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long itemId,
			@RequestBody RecordItemDto itemDto) {
		try {
			Long memberId = principal.getMember().getMemberId();
			recordService.modifyRecordItem(itemId, memberId, itemDto);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}	
	
	// 항목 삭제
	@PostMapping("/mypage/record/item/delete/{itemId}")
	public ResponseEntity<Boolean> reocrdItemModify(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable Long itemId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			recordService.deleteRecordItem(itemId, memberId);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}	
	
	// 전체 삭제(파일+항목)
	@PostMapping("/mypage/record/delete")
	public ResponseEntity<Boolean> reocrdItemModify(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			recordService.deleteRecordAll(memberId);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}		
}
