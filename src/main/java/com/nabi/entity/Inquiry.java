package com.nabi.entity;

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

import com.nabi.dto.InquiryDto;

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
@Table(name = "inquiry")
public class Inquiry {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "inquiry_id", nullable = false)
	private Long inquiryId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "category", length = 20, nullable = false)
	private String category;

	@Column(name = "title", length = 200, nullable = false)
	private String title;

	@Column(name = "content", nullable = false, columnDefinition = "TEXT")
	private String content;

	@Column(name = "file_name", length = 255)
	private String fileName;

	@ColumnDefault("'WAIT'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@Column(name = "answer", columnDefinition = "TEXT")
	private String answer;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "answered_by")
	private Member answeredBy;

	@Column(name = "answered_at")
	private LocalDateTime answeredAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "file_path", length = 500)
	private String filePath;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (status == null) status = "WAIT";
	}

	public InquiryDto toDto() {
		return InquiryDto.builder()
				.inquiryId(inquiryId)
				.memberId(member == null ? null : member.getMemberId())
				.category(category)
				.title(title)
				.content(content)
				.fileName(fileName)
				.status(status)
				.answer(answer)
				.answeredBy(answeredBy == null ? null : answeredBy.getMemberId())
				.answeredAt(answeredAt)
				.createdAt(createdAt)
				.filePath(filePath)
				.memberName(member == null ? null : member.getName())
				.build();
	}
}
