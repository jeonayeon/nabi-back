package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Goal;
import com.nabi.entity.Member;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GoalDto {
	private Long memberId;
	private String tracks;
	private String fields;
	private String career;
	private String univ;
	private LocalDateTime updatedAt;

	public Goal toEntity() {
		return Goal.builder()
				.memberId(memberId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.tracks(tracks)
				.fields(fields)
				.career(career)
				.univ(univ)
				.updatedAt(updatedAt)
				.build();
	}
}
