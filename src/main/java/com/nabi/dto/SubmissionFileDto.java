package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.SubmissionFile;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SubmissionFileDto {
	private Long fileId;
	private Long submissionId;
	private Long memberId;
	private String originalName;
	private String storageKey;
	private String mimeType;
	private Long fileSize;
	private Integer sortNo;
	private LocalDateTime createdAt;

	public SubmissionFile toEntity() {
		return SubmissionFile.builder()
				.fileId(fileId)
				.submission(submissionId == null ? null : ProblemSubmission.builder().submissionId(submissionId).build())
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.originalName(originalName)
				.storageKey(storageKey)
				.mimeType(mimeType)
				.fileSize(fileSize)
				.sortNo(sortNo)
				.createdAt(createdAt)
				.build();
	}
}
