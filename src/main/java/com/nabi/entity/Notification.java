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
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import com.nabi.dto.NotificationDto;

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
@Table(name = "notification")
public class Notification {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "noti_id", nullable = false)
	private Long notiId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "sender_id")
	private Member sender;

	@Column(name = "category", length = 20, nullable = false)
	private String category;

	@Column(name = "title", length = 200)
	private String title;

	@Column(name = "content", nullable = false, columnDefinition = "TEXT")
	private String content;

	@Column(name = "link_url", length = 500)
	private String linkUrl;

	@ColumnDefault("false")
	@Column(name = "is_read", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean isRead;

	@Column(name = "sent_at")
	private LocalDateTime sentAt;

	@Column(name = "read_at")
	private LocalDateTime readAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "batch_key", length = 100)
	private String batchKey;

	@Column(name = "target_type", length = 30)
	private String targetType;

	@Column(name = "target_condition", columnDefinition = "JSON")
	private String targetCondition;

	@Column(name = "scheduled_at")
	private LocalDateTime scheduledAt;

	@ColumnDefault("'PENDING'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (isRead == null) isRead = false;
		if (status == null) status = "PENDING";
	}

	public NotificationDto toDto() {
		return NotificationDto.builder()
				.notiId(notiId)
				.memberId(member == null ? null : member.getMemberId())
				.senderId(sender == null ? null : sender.getMemberId())
				.category(category)
				.title(title)
				.content(content)
				.linkUrl(linkUrl)
				.isRead(isRead)
				.sentAt(sentAt)
				.readAt(readAt)
				.createdAt(createdAt)
				.batchKey(batchKey)
				.targetType(targetType)
				.targetCondition(targetCondition)
				.scheduledAt(scheduledAt)
				.status(status)
				.sendName(sender == null ? null : sender.getName())
				.recvName(member == null ? null : member.getName())
				.build();
	}
}
