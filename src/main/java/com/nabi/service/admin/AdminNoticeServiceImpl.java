package com.nabi.service.admin;

import java.io.File;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.nabi.dto.BoardDto;
import com.nabi.entity.Board;
import com.nabi.repository.BoardRepository;
import com.nabi.util.PageInfo;


@Service
public class AdminNoticeServiceImpl implements AdminNoticeService {
	
	@Autowired
	private BoardRepository boardRepository;
	
	private static final int PAGE_SIZE = 10; 
	
	@Value("${dupload}")
	private String dupload;
	
	
	
	// 1. 
	@Override
	public List<BoardDto> boardList(int page) throws Exception {
		
		Pageable pageable = PageRequest.of(page-1, PAGE_SIZE, Sort.by("createdAt").descending());
		
		List<Board> boardList = boardRepository.findAll(pageable).getContent();
		
		return boardList.stream().map(Board::toDto).collect(Collectors.toList());
	}

	@Override
	public PageInfo boardPageInfo(int page) throws Exception {
		
		long totalCount = boardRepository.count();
	    return PageInfo.of(page, PAGE_SIZE, totalCount);
	}

	
	
	// 2. 
	@Override
	public BoardDto boardDetail(Long boardId) throws Exception {
		
		Board boardDetail = boardRepository.findById(boardId).orElseThrow(()->new Exception("존재하지 않는 공지건입니다."));
		return boardDetail.toDto();
	}

	
	
	// 3. 
	@Override
	public Long boardRegist(BoardDto boardDto, MultipartFile dfile) throws Exception {
		
		if (dfile != null && !dfile.isEmpty()) {
			File upFile = new File(dupload, dfile.getOriginalFilename());
			dfile.transferTo(upFile);
			boardDto.setFileName(dfile.getOriginalFilename());
		}
			
		Board board = boardDto.toEntity();
		boardRepository.save(board);
		
		return board.getBoardId();
	}

}
