package com.nabi.service.footer;

import java.io.File;
import java.util.List;

import com.nabi.dto.BoardDto;
import com.nabi.util.PageInfo;

public interface FooterService {
	// 공지사항 목록
	List<BoardDto> noticeList(PageInfo pageInfo) throws Exception;
	// 공지사항 상세
	BoardDto noticeDetail(Long boardId) throws Exception;
	// 공지사항 첨부파일 다운로드
	BoardDto noticeFileDownload(Long boardId) throws Exception;
}
