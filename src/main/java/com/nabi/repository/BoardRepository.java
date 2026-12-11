package com.nabi.repository;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.entity.Board;

public interface BoardRepository extends JpaRepository<Board, Long> {

	// 전체 목록 - type(NOTICE), 고정 우선, 공개 + 게시기간 안인 것만, 최신순
	@Query("SELECT b FROM Board b WHERE b.type = :type AND b.isPublic = true " +
	       "AND b.startDate <= :today AND b.endDate >= :today " +
	       "ORDER BY b.isPinned DESC, b.createdAt DESC")
	Page<Board> findVisibleNotices(@Param("type") String type, @Param("today") LocalDate today, Pageable pageable);

	// 공지 상세 보기 - BoardId, type(NOTICE), 공개 + 게시기간 안
	@Query("SELECT b FROM Board b WHERE b.boardId = :boardId AND b.type = :type AND b.isPublic = true " +
	       "AND b.startDate <= :today AND b.endDate >= :today")
	Optional<Board> findVisibleNoticeDetail(@Param("boardId") Long boardId, @Param("type") String type, @Param("today") LocalDate today);
}