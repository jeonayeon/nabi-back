package com.nabi.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Board;

public interface BoardRepository extends JpaRepository<Board, Long> {
	// 전체 목록 - type(NOTICE), 고정 우선, 공개만, 최신순
	Page<Board> findByTypeAndIsPublicTrueOrderByIsPinnedDescCreatedAtDesc(String type, Pageable pageable);
	
	// 공지 상세 보기 - BoardId, type(NOTICE), 공개
	Optional<Board> findByBoardIdAndTypeAndIsPublicTrue(Long boardId, String type);
}
