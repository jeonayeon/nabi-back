package com.nabi.dto;

import com.nabi.entity.Jokbo;
import com.nabi.entity.JokboItem;
import com.nabi.entity.Question;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JokboItemDto {
	private Long itemId;
	private Long jokboId;
	private Long questionId;
	private String itemNo;
	private String itemType;
	private String itemKind;
	private String essayTopic;
	private String answer;

	public JokboItem toEntity() {
		return JokboItem.builder()
				.itemId(itemId)
				.jokbo(jokboId == null ? null : Jokbo.builder().jokboId(jokboId).build())
				.question(questionId == null ? null : Question.builder().questionId(questionId).build())
				.itemNo(itemNo)
				.itemType(itemType)
				.itemKind(itemKind)
				.essayTopic(essayTopic)
				.answer(answer)
				.build();
	}
}
