package com.nabi.controller.admin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.BoardDto;
import com.nabi.service.admin.AdminNoticeService;
import com.nabi.util.PageInfo;




@RestController
public class AdminNoticeController {
	
	
	@Autowired
	private AdminNoticeService adminNoticeService;
	
	
	// 1. 
	@PostMapping("/admin/boardList")
	public ResponseEntity<Map<String, Object>> boardList(@RequestParam(name="page", defaultValue="1") int page) throws Exception {
		
		Map<String, Object> result = new HashMap<>();
		
		try {
			List<BoardDto> boardList = adminNoticeService.boardList(page);
			PageInfo pageInfo = adminNoticeService.boardPageInfo(page);
			
			result.put("boardList", boardList);
			result.put("pageInfo", pageInfo);
			
			return ResponseEntity.ok(result);
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	} 
	
	
	// 2. 
	@PostMapping("/admin/boardDetail")
	public ResponseEntity<BoardDto> boardDetail(@RequestParam(name="boardId") Long boardId) throws Exception {
		
		try {
			return ResponseEntity.ok(adminNoticeService.boardDetail(boardId));
		} catch (Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().body(null);
		}
	}
	
	
//	// 3. 
//	@PostMapping("/admin/boardRegist")
//	public ResponseEntity<Long> boardRegist(BoardDto boardDto,
//										@RequestParam(name="dfile", required=false) MultipartFile dfile) {
//		
//		try {
//			Integer num = adminNoticeService.boardRegist(boardDto, dfile);
//			return ResponseEntity.ok(num);
//		} catch (Exception e) {
//			e.printStackTrace();
//			return ResponseEntity.badRequest().body(null);
//		}
//	}
	

}
