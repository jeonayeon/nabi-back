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

import com.nabi.dto.PointHistoryDto;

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
@Table(name = "point_history")
public class PointHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "point_id", nullable = false)
	private Long pointId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "type", length = 20, nullable = false)
	private String type;

	@Column(name = "amount", nullable = false)
	private Long amount;

	@Column(name = "balance", nullable = false)
	private Long balance;

	@Column(name = "content", length = 300, nullable = false)
	private String content;

	@Column(name = "ref_type", length = 30)
	private String refType;

	@Column(name = "ref_id")
	private Long refId;

	@Column(name = "event_key", length = 150, nullable = false, unique = true)
	private String eventKey;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "processed_by")
	private Member processedBy;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	public PointHistoryDto toDto() {
		return PointHistoryDto.builder()
				.pointId(pointId)
				.memberId(member == null ? null : member.getMemberId())
				.type(type)
				.amount(amount)
				.balance(balance)
				.content(content)
				.refType(refType)
				.refId(refId)
				.eventKey(eventKey)
				.processedBy(processedBy == null ? null : processedBy.getMemberId())
				.createdAt(createdAt)
				.build();
	}
}
