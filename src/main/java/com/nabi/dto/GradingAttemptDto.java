package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.GradingAttempt;
import com.nabi.entity.ProblemSubmission;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GradingAttemptDto {
	private Long attemptId;
	private Long submissionId;
	private String requestKey;
	private String status;
	private LocalDateTime startedAt;
	private LocalDateTime finishedAt;

	public GradingAttempt toEntity() {
		return GradingAttempt.builder()
				.attemptId(attemptId)
				.submission(submissionId == null ? null : ProblemSubmission.builder().submissionId(submissionId).build())
				.requestKey(requestKey)
				.status(status)
				.startedAt(startedAt)
				.finishedAt(finishedAt)
				.build();
	}
}
