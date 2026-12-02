package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.RecordFile;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecordFileDto {
	private Long recordFileId;
	private Long memberId;
	private String fileName;
	private LocalDateTime createdAt;

	public RecordFile toEntity() {
		return RecordFile.builder()
				.recordFileId(recordFileId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.fileName(fileName)
				.createdAt(createdAt)
				.build();
	}
}
