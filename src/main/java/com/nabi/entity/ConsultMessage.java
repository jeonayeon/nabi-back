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

import com.nabi.dto.ConsultMessageDto;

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
@Table(name = "consult_message")
public class ConsultMessage {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "message_id", nullable = false)
	private Long messageId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "consult_id", nullable = false)
	private Consult consult;

	@Column(name = "role", length = 10, nullable = false)
	private String role;

	@Column(name = "turn_no", nullable = false)
	private Integer turnNo;

	@Column(name = "content", nullable = false, columnDefinition = "LONGTEXT")
	private String content;

	@Column(name = "table_data", columnDefinition = "JSON")
	private String tableData;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	public ConsultMessageDto toDto() {
		return ConsultMessageDto.builder()
				.messageId(messageId)
				.consultId(consult == null ? null : consult.getConsultId())
				.role(role)
				.turnNo(turnNo)
				.content(content)
				.tableData(tableData)
				.createdAt(createdAt)
				.build();
	}
}
