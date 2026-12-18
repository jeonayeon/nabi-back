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
import javax.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;

import com.nabi.dto.SubmissionFileDto;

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
@Table(name = "submission_file")
public class SubmissionFile {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "file_id", nullable = false)
	private Long fileId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "submission_id", nullable = false)
	private ProblemSubmission submission;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "original_name", length = 255, nullable = false)
	private String originalName;

	@Column(name = "storage_key", length = 500, nullable = false)
	private String storageKey;

	@Column(name = "mime_type", length = 100, nullable = false)
	private String mimeType;

	@Column(name = "file_size", nullable = false)
	private Long fileSize;
	
	// 이미지 또는 PDF 실제 페이지 수
	@Column(name = "page_count")
	private Integer pageCount;

	@Column(name = "sort_no", nullable = false)
	private Integer sortNo;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	public SubmissionFileDto toDto() {
		return SubmissionFileDto.builder()
				.fileId(fileId)
				.submissionId(submission == null ? null : submission.getSubmissionId())
				.memberId(member == null ? null : member.getMemberId())
				.originalName(originalName)
				.storageKey(storageKey)
				.mimeType(mimeType)
				.fileSize(fileSize)
				.sortNo(sortNo)
				.createdAt(createdAt)
				.build();
	}
}
