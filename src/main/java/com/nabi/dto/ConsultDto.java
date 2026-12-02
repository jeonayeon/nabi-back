package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Consult;
import com.nabi.entity.Member;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConsultDto {
	private Long consultId;
	private Long memberId;
	private String type;
	private String tracks;
	private String title;
	private Integer turnCnt;
	private LocalDateTime endedAt;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;

	public Consult toEntity() {
		return Consult.builder()
				.consultId(consultId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.type(type)
				.tracks(tracks)
				.title(title)
				.turnCnt(turnCnt)
				.endedAt(endedAt)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}
