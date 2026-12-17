package com.nabi.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.BoardDto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "board")
public class Board {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "board_id", nullable = false)
	private Long boardId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "author_id")
	private Member author;

	@Column(name = "type", length = 20, nullable = false)
	private String type;

	@Column(name = "category", length = 30)
	private String category;

	@Column(name = "title", length = 300, nullable = false)
	private String title;

	@Column(name = "content", nullable = false, columnDefinition = "LONGTEXT")
	private String content;

	@ColumnDefault("true")
	@Column(name = "is_public", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean isPublic;

	@ColumnDefault("false")
	@Column(name = "is_pinned", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean isPinned;

	@Column(name = "file_name", length = 500)
	private String fileName;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable=false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	@Column(name = "file_path", length = 500)
	private String filePath;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (isPublic == null) isPublic = true;
		if (isPinned == null) isPinned = false;
	}
	
	// 추가
	@Column(name = "start_date")
	private LocalDate startDate;
	
	@Column(name = "end_date")
	private LocalDate endDate;
	
	
	

	public BoardDto toDto() {
		return BoardDto.builder()
				.boardId(boardId)
				.authorId(author == null ? null : author.getMemberId())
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
