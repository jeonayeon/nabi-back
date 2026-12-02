package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Study;
import com.nabi.entity.StudyAttempt;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudyAttemptDto {
	private Long attemptId;
	private Long studyId;
	private String attemptType;
	private Integer attemptNo;
	private LocalDateTime startedAt;
	private LocalDateTime submittedAt;
	private String aiDiagnosis;

	public StudyAttempt toEntity() {
		return StudyAttempt.builder()
				.attemptId(attemptId)
				.study(studyId == null ? null : Study.builder().studyId(studyId).build())
				.attemptType(attemptType)
				.attemptNo(attemptNo)
				.startedAt(startedAt)
				.submittedAt(submittedAt)
				.aiDiagnosis(aiDiagnosis)
				.build();
	}
}
