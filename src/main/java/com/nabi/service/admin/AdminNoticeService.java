package com.nabi.service.admin;

import java.util.List;

import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.BoardDto;
import com.nabi.util.PageInfo;



public interface AdminNoticeService {
	
	// 1. 
	List<BoardDto> boardList(int page) throws Exception;
	PageInfo boardPageInfo(int page) throws Exception;
	
	// 2.
	BoardDto boardDetail(Long boardId) throws Exception;
	
	// 3.
	Long boardRegist(BoardDto boardDto, MultipartFile dfile) throws Exception;
	
	// 4. 

}
