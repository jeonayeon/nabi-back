package com.nabi.controller.admin;

import java.io.File;
import java.net.URLEncoder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.InquiryDto;
import com.nabi.service.admin.AdminInquiryService;
import com.nabi.util.PageInfo;

@RestController
public class AdminInquiryController {
	
	
	@Autowired
	private AdminInquiryService adminInquiryService;

	// application.properties 의 dupload 경로 주입 (문의 첨부파일 저장 위치)
	@Value("${dupload}")
	private String dupload;
	
	
	
	// 1.
	@PostMapping("/admin/inquiryList")
	public ResponseEntity<Map<String, Object>> inquiryList(@RequestParam(name="page", defaultValue="1") int page) throws Exception {
		
		Map<String, Object> result = new HashMap<>();
		
		try {
			List<InquiryDto> inquiryList = adminInquiryService.inquiryList(page);
			PageInfo pageInfo = adminInquiryService.inquiryPageInfo(page);
			
			result.put("inquiryList", inquiryList);
			result.put("pageInfo", pageInfo);
			
			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}


	
	// 2. 
	@PostMapping("/admin/inquiryDetail")
	public ResponseEntity<InquiryDto> inquiryDetail(@RequestParam(name="inquiryId") Long inquiryId) throws Exception {
		
		try {
			return ResponseEntity.ok(adminInquiryService.inquiryDetail(inquiryId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	
	// 3.
	@PostMapping("/admin/inquiryAnswer")
	public ResponseEntity<Long> inquiryAnswer(@RequestParam(name="inquiryId") Long inquiryId,
											  @RequestParam(name="answer") String answer) {

		try {
			return ResponseEntity.ok(adminInquiryService.inquiryAnswer(inquiryId, answer));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}


	// 4. 관리자용 첨부파일 다운로드/미리보기
	//    팀원의 /mypage/inquiry/download 는 작성자 본인만 받을 수 있어서 관리자는 못 씀 → 별도로 분리
	//    로직은 mypage 쪽과 동일 (dupload 폴더에서 파일 꺼내기 + 원본 파일명 복원)
	@GetMapping("/admin/inquiry/download/{inquiryId}")
	public ResponseEntity<Resource> inquiryDownload(@PathVariable("inquiryId") Long inquiryId) {
		try {
			InquiryDto inquiry = adminInquiryService.inquiryDownload(inquiryId);

			File file = new File(dupload, inquiry.getFileName());
			if (!file.exists()) return ResponseEntity.notFound().build();

			Resource resource = new FileSystemResource(file);
			// 저장된 파일명이 "숫자_숫자_원본파일명" 형식이라, 앞부분 떼고 원본 파일명만 노출
			String origName = inquiry.getFileName().replaceFirst("^\\d+_\\d+_", "");
			String encName = URLEncoder.encode(origName, "UTF-8").replace("+", "%20");

			return ResponseEntity.ok()
					.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encName)
					.contentType(MediaType.APPLICATION_OCTET_STREAM)
					.body(resource);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
}
	
