package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.Roadmap;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoadmapDto {
	private Long roadmapId;
	private Long memberId;
	private String type;
	private Boolean isCurrent;
	private String targetText;
	private String content;
	private String currentType;
	private String consultIds;
	private LocalDateTime createdAt;

	public Roadmap toEntity() {
		return Roadmap.builder()
				.roadmapId(roadmapId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.type(type)
				.isCurrent(isCurrent)
				.targetText(targetText)
				.content(content)
				.currentType(currentType)
				.consultIds(consultIds)
				.createdAt(createdAt)
				.build();
	}
}
