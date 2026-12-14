package com.nabi.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.format.annotation.DateTimeFormat;

import com.nabi.entity.Board;
import com.nabi.entity.Member;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BoardDto {
	private Long boardId;
	private Long authorId;
	private String type;
	private String category;
	private String title;
	private String content;
	private Boolean isPublic;
	private Boolean isPinned;
	private String fileName;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;
	private String filePath;
	
	// 추가
	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate startDate;

	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate endDate;

	public Board toEntity() {
		return Board.builder()
				.boardId(boardId)
				.author(authorId == null ? null : Member.builder().memberId(authorId).build())
				.type(type)
				.category(category)
				.title(title)
				.content(content)
				.isPublic(isPublic)
				.isPinned(isPinned)
				.fileName(fileName)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.filePath(filePath)
				.startDate(startDate)
				.endDate(endDate)
				.build();
	}
}
