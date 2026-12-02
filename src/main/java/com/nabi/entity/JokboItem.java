package com.nabi.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import com.nabi.dto.JokboItemDto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "jokbo_item")
public class JokboItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "item_id", nullable = false)
	private Long itemId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "jokbo_id", nullable = false)
	private Jokbo jokbo;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "question_id")
	private Question question;

	@Column(name = "item_no", length = 30, nullable = false)
	private String itemNo;

	@Column(name = "item_type", length = 10, nullable = false)
	private String itemType;

	@Column(name = "item_kind", length = 100)
	private String itemKind;

	@Column(name = "essay_topic", length = 200)
	private String essayTopic;

	@Column(name = "answer", columnDefinition = "TEXT")
	private String answer;

	public JokboItemDto toDto() {
		return JokboItemDto.builder()
				.itemId(itemId)
				.jokboId(jokbo == null ? null : jokbo.getJokboId())
				.questionId(question == null ? null : question.getQuestionId())
				.itemNo(itemNo)
				.itemType(itemType)
				.itemKind(itemKind)
				.essayTopic(essayTopic)
				.answer(answer)
				.build();
	}
}
