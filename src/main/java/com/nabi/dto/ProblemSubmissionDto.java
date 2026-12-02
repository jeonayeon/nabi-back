package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.Study;
import com.nabi.entity.Subject;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProblemSubmissionDto {
	private Long submissionId;
	private Long memberId;
	private Long studyId;
	private String inputType;
	private String learningType;
	private String subjectCode;
	private String status;
	private LocalDateTime confirmedAt;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;
	private String etc;

	public ProblemSubmission toEntity() {
		return ProblemSubmission.builder()
				.submissionId(submissionId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.study(studyId == null ? null : Study.builder().studyId(studyId).build())
				.inputType(inputType)
				.learningType(learningType)
				.subjectCode(subjectCode == null ? null : Subject.builder().subjectCode(subjectCode).build())
				.status(status)
				.confirmedAt(confirmedAt)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.etc(etc)
				.build();
	}
}
