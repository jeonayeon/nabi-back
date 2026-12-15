package com.nabi.dto;

import java.time.LocalDateTime;

import com.nabi.entity.Member;
import com.nabi.entity.Notification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationDto {
	private Long notiId;
	private Long memberId;
	private Long senderId;
	private String category;
	private String title;
	private String content;
	private String linkUrl;
	private Boolean isRead;
	private LocalDateTime sentAt;
	private LocalDateTime readAt;
	private LocalDateTime createdAt;
	private String batchKey;
	private String targetType;
	private String targetCondition;
	private LocalDateTime scheduledAt;
	private String status;

	// 추가
	private String sendName;
	private String recvName;
	
	public Notification toEntity() {
		return Notification.builder()
				.notiId(notiId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.sender(senderId == null ? null : Member.builder().memberId(senderId).build())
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
				.build();
	}
}
