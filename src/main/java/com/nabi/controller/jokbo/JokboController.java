package com.nabi.controller.jokbo;

import java.io.File;
import java.net.URLEncoder;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.jokbo.JokboService;
import com.nabi.util.PageInfo;
import com.nabi.util.PdfUtil;

@RestController
public class JokboController {
	
	@Autowired
	private JokboService jokboService;
	
	// 보유 중인 족보 목록 - 10개씩
	@GetMapping("/jokbo/owned")
	public ResponseEntity<Map<String, Object>> jokboOwned(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam(name="page", defaultValue = "1") Integer page) {
		try {
			PageInfo pageInfo = new PageInfo(page);
			Long memberId = principal.getMember().getMemberId();
			// {list, totalCount} + pageInfo
			Map<String, Object> res = jokboService.ownedList(memberId, pageInfo);
			res.put("pageInfo", pageInfo);
			return ResponseEntity.ok(res);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 족보 정보
	@GetMapping("/jokbo/view/{jokboId}")
	public ResponseEntity<Map<String, Object>> ownedInfo(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("jokboId") Long jokboId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(jokboService.ownedInfo(memberId, jokboId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 족보 이미지
	@GetMapping("/jokbo/view/{jokboId}/{no}")
	public ResponseEntity<Resource> ownedPage(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("jokboId") Long jokboId,
			@PathVariable("no") Integer no) {
		try {
			Long memberId = principal.getMember().getMemberId();
			File file = jokboService.pageFile(memberId, jokboId, no);
			
			// 파일 종류 알아내서 그대로 알려줌 - 모르면 이미지 기본값, 안 보내면 이게 이미지인지 pdf인지 모름
			String type = Files.probeContentType(file.toPath());
			return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(type == null ? "image/jpeg" : type))
				.body(new FileSystemResource(file)); // 실제로는 이게 나감 → 이미지 대신 JSON
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}	
	
	// 족보 pdf 다운 - 파일 이름 화면에서 정함
	// 다운 버튼 누르면 서버에서 pdf 생성하고 전달
	@GetMapping("/jokbo/download/{jokboId}")
	public ResponseEntity<byte[]> jokboDownload(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("jokboId") Long jokboId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			
			// 서비스에 회원 번호와 족보 번호 전달
			// 서비스에서 다운로드 권한을 확인하고 이미지들을 PDF로 변환
			// 반환값: PDF 파일 이름(name)과 PDF 데이터(pdf)가 담긴 Map
			Map<String, Object> res = jokboService.downloadPdf(memberId, jokboId);
			
			// 서비스에서 전달받은 PDF 파일 이름을 UTF-8로 인코딩
			// 한글이나 공백이 포함된 파일 이름이 깨지지 않도록 처리
			String encName = URLEncoder.encode(
					res.get("name").toString(), "UTF-8"
			).replace("+", "%20");
			
			// PDF 데이터를 사용자에게 응답으로 전달
			// ResponseEntity.ok() - HTTP 상태 코드 200(요청 성공)
			return ResponseEntity.ok()
				// 다운로드 파일 이름 지정
				// filename*을 사용하면 한글 파일 이름도 정상적으로 전달 가능
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encName)					
				// contentType(MediaType.APPLICATION_PDF) - 응답 데이터가 pdf라는 걸 알려줌
				.contentType(MediaType.APPLICATION_PDF)
				// body(pdf) - 실제 pdf 데이터를 응답 본문에 넣음
				.body((byte[]) res.get("pdf"));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 족보 목록 - 검색 조건은 다 선택사항, 5개씩
	@GetMapping("/jokbo/list")
	public ResponseEntity<Map<String, Object>> jokboList(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam(name="page", defaultValue = "1") Integer page,
			@RequestParam(name="mySchool", defaultValue = "false") boolean mySchool,
			@RequestParam(name="year", required = false) Integer year,
			@RequestParam(name="grade", required = false) List<Integer> grade,
			@RequestParam(name="subject", required = false) List<String> subject,
			@RequestParam(name="exam", required = false) List<String> exam,
			@RequestParam(name="schoolName", required = false) String schoolName) {
		try {
			Long memberId = principal.getMember().getMemberId();
			PageInfo pageInfo = new PageInfo(page);
			Map<String, Object> res = jokboService.jokboList(memberId, mySchool, schoolName, year, exam, grade, subject, pageInfo);
			res.put("pageInfo", pageInfo);
			return ResponseEntity.ok(res);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 내가 올린 족보
	@GetMapping("/jokbo/mine")
	public ResponseEntity<Map<String, Object>> jokboMine(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam(name="page", defaultValue = "1") Integer page) {
		try {
			PageInfo pageInfo = new PageInfo(page);
			Long memberId = principal.getMember().getMemberId();
			Map<String, Object> res = jokboService.mineList(memberId, pageInfo);
			res.put("pageInfo", pageInfo);
			return ResponseEntity.ok(res);
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	// 족보 구매
	@PostMapping("/jokbo/buy/{jokboId}")
	public ResponseEntity<Object> buyJokbo(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("jokboId") Long jokboId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(jokboService.buyJokbo(memberId, jokboId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}	
	
	// 시험지 올리기 모달 - 내 학교 이름
	@GetMapping("/jokbo/upload/info")
	public ResponseEntity<Object> uploadInfo(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(jokboService.uploadInfo(memberId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}
	
	// 시험지 올리기 - multipart (정보 + 사진 여러 장)
	@PostMapping("/jokbo/upload")
	public ResponseEntity<Object> uploadJokbo(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam("subjectCode") String subjectCode,
			@RequestParam("subject") String subject,
			@RequestParam("grade") Integer grade,
			@RequestParam("semester") Integer semester,
			@RequestParam("examType") String examType,
			@RequestParam("year") Integer year,
			@RequestParam("files") List<MultipartFile> files) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(jokboService.uploadJokbo(memberId, subjectCode, subject, grade, semester, examType, year, files));
		} catch(Exception e) {
			e.printStackTrace();
			// "JPG, PNG 사진만..." 그대로 화면에
			return ResponseEntity.badRequest().body(e.getMessage()); 
		}
	}
		
	
	// 문항 인식 - 처음이면 AI, 이미 했으면 저장된 결과
	@PostMapping("/jokbo/recognize/{jokboId}")
	public ResponseEntity<Object> recognize(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("jokboId") Long jokboId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(jokboService.recognize(memberId, jokboId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}
	
	
	// 확인 모달 저장 - body: {"items":[{"itemId":1,"type":"CHOICE","pick":"3","answer":"3"}, ...]}
	@PostMapping("/jokbo/confirm/{jokboId}")
	public ResponseEntity<Object> confirmItems(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("jokboId") Long jokboId,
			@RequestBody Map<String, Object> body) {
		try {
			Long memberId = principal.getMember().getMemberId();
			List<Map<String, Object>> items = (List<Map<String, Object>>) body.get("items");
			return ResponseEntity.ok(jokboService.confirmItems(memberId, jokboId, items));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}	
	
	
	// 작성 중 취소 - 올리기 전에 창 닫으면 사진·인식 결과 삭제
	@PostMapping("/jokbo/cancel/{jokboId}")
	public ResponseEntity<Object> cancelDraft(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("jokboId") Long jokboId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			jokboService.cancelDraft(memberId, jokboId);
			return ResponseEntity.ok().build();
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}
	
	// 경향 새로고침 - 분석 안 된 승인 족보 분석
	@PostMapping("/jokbo/analyze/pending")
	public ResponseEntity<Object> analyzePending(
			@AuthenticationPrincipal PrincipalDetails principal) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(jokboService.analyzePending(memberId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}	
	
	// 출제 · 오답 경향 - subject: 과목 코드(MATH 등), grade: 학년, exam: "2-FINAL" (둘 다 없으면 전체)
	@GetMapping("/jokbo/trend")
	public ResponseEntity<Object> trendJokbo(
			@AuthenticationPrincipal PrincipalDetails principal,
			@RequestParam("subject") String subject,
			@RequestParam(name = "grade", required = false) Integer grade,
			@RequestParam(name = "exam", required = false) String exam) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok(jokboService.trend(memberId, subject, grade, exam));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}
	
	// 족보 답지 이미지 - 산 사람 · 올린 사람만, 없으면 400 + "답지가 없는 족보예요"
	@GetMapping("/jokbo/answers/{jokboId}")
	public ResponseEntity<Object> answerImage(
			@AuthenticationPrincipal PrincipalDetails principal,
			@PathVariable("jokboId") Long jokboId) {
		try {
			Long memberId = principal.getMember().getMemberId();
			return ResponseEntity.ok()
				.contentType(MediaType.IMAGE_PNG)
				.body(jokboService.answerImage(memberId, jokboId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(e.getMessage());
		}
	}
}
