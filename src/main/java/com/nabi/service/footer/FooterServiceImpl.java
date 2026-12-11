package com.nabi.service.footer;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.nabi.dto.BoardDto;
import com.nabi.entity.Board;
import com.nabi.repository.BoardRepository;
import com.nabi.util.PageInfo;

@Service
public class FooterServiceImpl implements FooterService {

	@Autowired
	private BoardRepository boardRepository;
	@Value("${dupload}")
	private String dupload;
	
	@Override
	public List<BoardDto> noticeList(PageInfo pageInfo) throws Exception {
		PageRequest pageRequest = PageRequest.of(pageInfo.getCurPage()-1, 10);
		
		Page<Board> page = boardRepository.findVisibleNotices("NOTICE", LocalDate.now(), pageRequest);
		
		Integer allPage = page.getTotalPages();
		Integer startPage = (pageInfo.getCurPage()-1)/10*10+1;
		Integer endPage = Math.min(startPage+10, allPage);
		
		pageInfo.setAllPage(allPage);
		pageInfo.setStartPage(startPage);
		pageInfo.setEndPage(endPage);
		
		return page
				.getContent()
				.stream()
				.map(b -> b.toDto())
				.collect(Collectors.toList());
	}

	@Override
	public BoardDto noticeDetail(Long boardId) throws Exception {
		Board board = boardRepository.findVisibleNoticeDetail(boardId, "NOTICE", LocalDate.now())
				.orElseThrow(()->new Exception("공지 없음"));
		return board.toDto();
	}

	@Override
	public BoardDto noticeFileDownload(Long boardId) throws Exception {
		Board board = boardRepository.findVisibleNoticeDetail(boardId, "NOTICE", LocalDate.now())
				.orElseThrow(()->new Exception("공지 없음"));
		if(board.getFileName() == null) throw new Exception("첨부파일 없음");
		return board.toDto();
	}
}