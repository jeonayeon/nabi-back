package com.nabi.controller.footer;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;

import org.springframework.http.HttpHeaders;
import java.net.URLEncoder;   
import com.nabi.dto.BoardDto;
import com.nabi.service.footer.FooterService;
import com.nabi.util.PageInfo;

@RestController
public class FooterController {
	
	@Autowired
	private FooterService footerService;
	@Value("${dupload}")
	private String dupload;
	
	@GetMapping("/service/notice/list")
	public ResponseEntity<Map<String, Object>> noticeList(@RequestParam(name="page", defaultValue="1") Integer page) {
		try {
			Map<String, Object> res = new HashMap<String, Object>();
			PageInfo pageInfo = new PageInfo(page);
			List<BoardDto> list = footerService.noticeList(pageInfo);
			
			res.put("pageInfo", pageInfo);
			res.put("list", list);
			return ResponseEntity.ok(res);
			
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	@GetMapping("/service/notice/list/{boardId}")
	public ResponseEntity<BoardDto> noticeDetail(@PathVariable("boardId") Long boardId) {
		try {
			return ResponseEntity.ok(footerService.noticeDetail(boardId));
		} catch(Exception e) {
			e.printStackTrace();
			return ResponseEntity.badRequest().build();
		}
	}
	
	@GetMapping("/service/notice/list/download/{boardId}")
	public ResponseEntity<Resource> noticeDownload(@PathVariable("boardId") Long boardId) {
		try {
			BoardDto notice = footerService.noticeFileDownload(boardId);

			File file = new File(dupload, notice.getFileName());
			if(!file.exists()) return ResponseEntity.notFound().build();
			
			Resource resource = new FileSystemResource(file);
			String encName = URLEncoder.encode(notice.getFileName(), "UTF-8").replace("+", "%20");
			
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

