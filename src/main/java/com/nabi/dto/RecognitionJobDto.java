package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.RecognitionJob;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecognitionJobDto {
	private Long jobId;
	private Long submissionId;
	private String status;
	private String errorMessage;
	private LocalDateTime createdAt;
	private LocalDateTime finishedAt;

	public RecognitionJob toEntity() {
		return RecognitionJob.builder()
				.jobId(jobId)
				.submissionId(submissionId)
				.status(status)
				.errorMessage(errorMessage)
				.createdAt(createdAt)
				.finishedAt(finishedAt)
				.build();
	}
}
