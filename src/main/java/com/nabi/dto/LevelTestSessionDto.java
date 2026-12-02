package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.LevelTestSession;
import com.nabi.entity.Member;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LevelTestSessionDto {
	private Long sessionId;
	private Long memberId;
	private Integer gradeLevel;
	private String scopeJson;
	private String subjectsJson;
	private String status;
	private Integer timeLimitMinutes;
	private LocalDateTime startedAt;
	private LocalDateTime submittedAt;
	private LocalDateTime completedAt;
	private String score;
	private String weakUnits;
	private String analysis;
	private LocalDateTime analyzedAt;
	private LocalDateTime createdAt;

	public LevelTestSession toEntity() {
		return LevelTestSession.builder()
				.sessionId(sessionId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.gradeLevel(gradeLevel)
				.scopeJson(scopeJson)
				.subjectsJson(subjectsJson)
				.status(status)
				.timeLimitMinutes(timeLimitMinutes)
				.startedAt(startedAt)
				.submittedAt(submittedAt)
				.completedAt(completedAt)
				.score(score)
				.weakUnits(weakUnits)
				.analysis(analysis)
				.analyzedAt(analyzedAt)
				.createdAt(createdAt)
				.build();
	}
}
