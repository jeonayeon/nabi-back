package com.nabi.dto;

import com.nabi.entity.GuideSetting;
import com.nabi.entity.Member;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GuideSettingDto {
	private Long memberId;
	private String pageKey;
	private Boolean hidden;

	public GuideSetting toEntity() {
		return GuideSetting.builder()
				.memberId(memberId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.pageKey(pageKey)
				.hidden(hidden)
				.build();
	}
}
