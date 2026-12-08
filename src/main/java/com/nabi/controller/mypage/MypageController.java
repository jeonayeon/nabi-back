package com.nabi.controller.mypage;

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
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.InquiryDto;
import com.nabi.dto.SchoolDto;
import com.nabi.dto.mypage.MyPageInfoDto;
import com.nabi.service.mypage.MypageService;
import com.nabi.util.PageInfo;

@RestController
public class MypageController {
	
	@Autowired
	private MypageService mypageService;
	@Value("${dupload}")
	private String dupload;
	
	@GetMapping("/mypage/myprofile")
	public ResponseEntity<MyPageInfoDto> myprofile(@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(mypageService.mypageInfo(memberId));
 		} catch(Exception e) {
 			e.printStackTrace();
 			return ResponseEntity.badRequest().build();
 		}
	}
	
	@PostMapping("/mypage/profileModify")
	public ResponseEntity<Boolean> profileModify(@AuthenticationPrincipal PrincipalDetails principal,
				MyPageInfoDto mypageInfoDto,
				@RequestParam(name="pfile", required=false) MultipartFile pfile,
				@RequestParam(name="delImg", required=false) Boolean delImg) {
		try {
			Long memberId = principal.getMember().getMemberId();
			mypageService.modifyMyPageInfo(memberId, mypageInfoDto, pfile, delImg);
			return ResponseEntity.ok(true);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(false);
		}
	}
	
	@GetMapping("/mypage/schoolSearch")
	public ResponseEntity<List<SchoolDto>> schoolSearch(@RequestParam("name") String name) {
		try {
			return ResponseEntity.ok(mypageService.searchSchool(name));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 문의 등록
	@PostMapping("/mypage/inquiry/write")
	public ResponseEntity<Long> inquiryReg(@AuthenticationPrincipal PrincipalDetails principal,
			InquiryDto inquiryDto, @RequestParam(name="dfile", required = false) MultipartFile dfile) {
		try {
			inquiryDto.setMemberId(principal.getMember().getMemberId()); // 작성자 = 로그인한 사람
			Long inquiryId = mypageService.regInquiry(inquiryDto, dfile);
			return ResponseEntity.ok(inquiryId);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 문의 목록
	@GetMapping("/mypage/inquiry/list")
	public ResponseEntity<Map<String, Object>> inquiryList(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam(name="page", defaultValue = "1") Integer page,
			@RequestParam(name="status", defaultValue = "전체") String status) {
		try {
			Map<String, Object> res = new HashMap<String, Object>();
			PageInfo pageInfo = new PageInfo(page);

			Long memberId = principal.getMember().getMemberId();
			
			List <InquiryDto> list = mypageService.inquiryList(memberId, status, pageInfo);
			
			res.put("pageInfo", pageInfo);
			res.put("list", list);
			return ResponseEntity.ok(res);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	@GetMapping("/mypage/inquiry/download/{inquiryId}")
	public ResponseEntity<Resource> inquiryDownload(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("inquiryId") Long inquiryId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			InquiryDto inquiry = mypageService.inquiryDownload(inquiryId, memberId);
			
			File file = new File(dupload, inquiry.getFileName());
			if(!file.exists()) return ResponseEntity.notFound().build();
			
			Resource resource = new FileSystemResource(file);
			String origName = inquiry.getFileName().replaceFirst("^\\d+_\\d+_", ""); // 번호 시간 떼기
			String encName = URLEncoder.encode(origName, "UTF-8").replace("+", "%20");
			
			return ResponseEntity.ok()
					.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encName)
					.contentType(MediaType.APPLICATION_OCTET_STREAM)
					.body(resource);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
		
	}
}
