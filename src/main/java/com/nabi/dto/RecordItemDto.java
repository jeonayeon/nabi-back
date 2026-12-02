package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.RecordFile;
import com.nabi.entity.RecordItem;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecordItemDto {
	private Long itemId;
	private Long memberId;
	private Long recordFileId;
	private String tab;
	private String area;
	private String title;
	private String gradePeriod;
	private String originText;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;

	public RecordItem toEntity() {
		return RecordItem.builder()
				.itemId(itemId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.recordFile(recordFileId == null ? null : RecordFile.builder().recordFileId(recordFileId).build())
				.tab(tab)
				.area(area)
				.title(title)
				.gradePeriod(gradePeriod)
				.originText(originText)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}
