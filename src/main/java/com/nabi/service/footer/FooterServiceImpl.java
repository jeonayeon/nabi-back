package com.nabi.service.footer;

import java.io.File;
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
		
		Page<Board> page = boardRepository.findByTypeAndIsPublicTrueOrderByIsPinnedDescCreatedAtDesc("NOTICE", pageRequest);
		
		Integer allPage = page.getTotalPages();
		Integer startPage = (pageInfo.getCurPage()-1)/10*10+1;
		Integer endPage = Math.min(startPage+10, allPage);
		
		pageInfo.setAllPage(allPage);
		pageInfo.setStartPage(startPage);
		pageInfo.setEndPage(endPage);
		
		return page // Page<Board> 목록 + 페이지 정보가 든 상자
				.getContent() // List<Board> 상자에서 목록만 꺼냄 [Board1, Board2, Board3]
				.stream() // Stream<Board> 하나씩 처리할 수 있게 줄 세움
				.map(b -> b.toDto()) // Stream<BoardDto> 하나씩 toDto()로 변환 [BoardDto1, BoardDto2, BoardDto3]
				.collect(Collectors.toList()); // List<BoardDto> 다시 List로 모음
	}

	@Override
	public BoardDto noticeDetail(Long boardId) throws Exception {
		Board board = boardRepository.findByBoardIdAndTypeAndIsPublicTrue(boardId, "NOTICE")
				.orElseThrow(()->new Exception("공지 없음"));
		return board.toDto();
	}

	@Override
	public BoardDto noticeFileDownload(Long boardId) throws Exception {
		Board board = boardRepository.findByBoardIdAndTypeAndIsPublicTrue(boardId, "NOTICE")
				.orElseThrow(()->new Exception("공지 없음"));
		if(board.getFileName() == null) throw new Exception("첨부파일 없음");
		return board.toDto();
	}
}
