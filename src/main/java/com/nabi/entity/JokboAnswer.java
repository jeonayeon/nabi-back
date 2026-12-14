package com.nabi.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;

import com.nabi.dto.JokboAnswerDto;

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
@Table(name = "jokbo_answer")
public class JokboAnswer {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "answer_id", nullable = false)
	private Long answerId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "jokbo_id", nullable = false)
	private Jokbo jokbo;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "item_id", nullable = false)
	private JokboItem item;

	@Column(name = "pick", columnDefinition = "TEXT")
	private String pick;

	@Column(name = "is_correct", columnDefinition = "BOOLEAN")
	private Boolean isCorrect;

	@Column(name = "mistake", columnDefinition = "TEXT")
	private String mistake;

	private String mistakeDetail;   // 구체적인 틀린 이유 (AI 분석)
	private String mistakeFix;      // 그 유형에서 고치는 법 (AI 분석)
	
	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	public JokboAnswerDto toDto() {
		return JokboAnswerDto.builder()
				.answerId(answerId)
				.jokboId(jokbo == null ? null : jokbo.getJokboId())
				.itemId(item == null ? null : item.getItemId())
				.pick(pick)
				.isCorrect(isCorrect)
				.mistake(mistake)
				.createdAt(createdAt)
				.build();
	}
}
