package com.nabi.controller.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.JokboDto;
import com.nabi.service.admin.AdminJokboService;
import com.nabi.util.PageInfo;



@RestController
public class AdminJokboController {
	
	
	@Autowired
	private AdminJokboService adminJokboService;
	
	
	// 1. 
	@PostMapping("/admin/jokboList")
	public ResponseEntity<Map<String, Object>> jokboList(@RequestParam(name="page", defaultValue="1") Integer page) {
		
		Map<String, Object> result = new HashMap<>();
		
		try {
			List<JokboDto> jokboList = adminJokboService.jokboList(page);
			PageInfo pageInfo = adminJokboService.jokboPageInfo(page);
			
			result.put("jokboList", jokboList);
			result.put("pageInfo", pageInfo);
			
			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}	
	}
	
	
	
	// 2.
	@PostMapping("/admin/jokboDetail")
	public ResponseEntity<JokboDto> jokboDetail(@RequestParam(name="jokboId") Long jokboId) {
		
		try {
			return ResponseEntity.ok(adminJokboService.jokboDetail(jokboId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
//	@GetMapping("/admin/jokboFile")
//	public ResponseEntity<Resource> jokboFile(@RequestParam Long jokboId) throws Exception {
//	    JokboDto jokbo = adminJokboService.jokboDetail(jokboId);
//	    
//	    Path filePath = Paths.get("업로드폴더경로", jokbo.getFileName());
//	    Resource resource = new UrlResource(filePath.toUri());
//	    
//	    return ResponseEntity.ok()
//	            .contentType(MediaType.APPLICATION_PDF)
//	            .body(resource);
//	}
	
	
	
	// 3. 
	@PostMapping("/admin/jokboReject")
	public ResponseEntity<Long> jokboReject(@RequestParam(name="jokboId") Long jokboId,
											@RequestParam(name="rejectReason") String rejectReason) {
		
		try {
			return ResponseEntity.ok(adminJokboService.jokboReject(jokboId, rejectReason));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	@PostMapping("/admin/jokboApprove")
	public ResponseEntity<Long> jokboApprove(@RequestParam(name="jokboId") Long jokboId,
											 @RequestParam(name="point") Long point) {
		
		try {
			return ResponseEntity.ok(adminJokboService.jokboApprove(jokboId, point));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	
	
	
}
