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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.RecordItemDto;
import com.nabi.service.mypage.RecordService;

@RestController // 화면(HTML)이 아니라 데이터(JSON)를 돌려주는 컨트롤러
public class RecordController {
	
	@Value("${gradeAiURL}")
	private String gradeAiURL; // 파이썬 서버 주소
	@Autowired
	private RecordService recordService;
	
	// 학생부 파일 인식 - 처음 올리기 + 새 파일 바꾸기
	// 흐름: PDF 받기 → 파이썬에 넘겨서 항목 나누기 → 받은 항목 저장 → 저장 개수 돌려줌
	@PostMapping("/mypage/record/upload")
	public ResponseEntity<Integer> recordUpload(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam("files") List<MultipartFile> files) {
		try {
			// 1. 형식 확인 - PDF 1개 또는 사진 여러 장
			if(files == null || files.isEmpty()) throw new Exception("파일 없음");
			List<String> okTypes = List.of("application/pdf", "image/jpeg", "image/png", "image/webp");
			for(MultipartFile f : files) {
				if(!okTypes.contains(f.getContentType())) throw new Exception("지원하지 않는 형식: " + f.getContentType());
			}
			
			// 2. 파이썬에 보낼 파일들 - 같은 이름으로 여러 개 담기
			MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
			for(MultipartFile f : files) {
				HttpHeaders fheaders = new HttpHeaders();
				// 파일마다 종류 그대로
				fheaders.setContentType(MediaType.parseMediaType(f.getContentType()));
				ByteArrayResource resource = new ByteArrayResource(f.getBytes()) {
					@Override
					public String getFilename() {
						return f.getOriginalFilename();
					}
				};
				body.add("files", new HttpEntity<>(resource, fheaders));
			};
			HttpHeaders headers = new HttpHeaders();
			headers.setContentType(MediaType.MULTIPART_FORM_DATA);
			
			// 3. 파이썬 호출 → {"items": [...]} 또는 {"error": "..."}
			RestTemplate restTemplate = new RestTemplate();
			Map<String, Object> result = restTemplate.postForObject(
					gradeAiURL + "/record/parse",
					new HttpEntity<>(body, headers),
					Map.class);
			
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
			// 5. 저장 - 사진 여러 장이면 "첫 파일 외 N장"으로 이름 저장
			String fileName = files.size() == 1
					? files.get(0).getOriginalFilename()
					: files.get(0).getOriginalFilename() + " 외 " + (files.size()-1) + "장";		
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
	
	
}
