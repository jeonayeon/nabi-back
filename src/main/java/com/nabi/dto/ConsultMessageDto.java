package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Consult;
import com.nabi.entity.ConsultMessage;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConsultMessageDto {
	private Long messageId;
	private Long consultId;
	private String role;
	private Integer turnNo;
	private String content;
	private String tableData;
	private LocalDateTime createdAt;

	public ConsultMessage toEntity() {
		return ConsultMessage.builder()
				.messageId(messageId)
				.consult(consultId == null ? null : Consult.builder().consultId(consultId).build())
				.role(role)
				.turnNo(turnNo)
				.content(content)
				.tableData(tableData)
				.createdAt(createdAt)
				.build();
	}
}
