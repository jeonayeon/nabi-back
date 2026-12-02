package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Jokbo;
import com.nabi.entity.JokboAnswer;
import com.nabi.entity.JokboItem;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JokboAnswerDto {
	private Long answerId;
	private Long jokboId;
	private Long itemId;
	private String pick;
	private Boolean isCorrect;
	private String mistake;
	private LocalDateTime createdAt;

	public JokboAnswer toEntity() {
		return JokboAnswer.builder()
				.answerId(answerId)
				.jokbo(jokboId == null ? null : Jokbo.builder().jokboId(jokboId).build())
				.item(itemId == null ? null : JokboItem.builder().itemId(itemId).build())
				.pick(pick)
				.isCorrect(isCorrect)
				.mistake(mistake)
				.createdAt(createdAt)
				.build();
	}
}
