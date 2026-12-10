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

import com.nabi.dto.ReportDto;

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
@Table(name = "report")
public class Report {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "report_id", nullable = false)
	private Long reportId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "target_type", length = 30, nullable = false)
	private String targetType;

	@Column(name = "target_id")
	private Long targetId;

	@Column(name = "title", length = 200)
	private String title;

	@Column(name = "reasons", nullable = false, columnDefinition = "JSON")
	private String reasons;

	@Column(name = "detail", columnDefinition = "TEXT")
	private String detail;

	@ColumnDefault("'WAIT'")
	@Column(name = "status", length = 20, nullable = false)
	private String status;

	@Column(name = "answer", columnDefinition = "TEXT")
	private String answer;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "answered_by")
	private Member answeredBy;

	@Column(name = "answered_at")
	private LocalDateTime answeredAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (status == null) status = "WAIT";
	}

	public ReportDto toDto() {
		return ReportDto.builder()
				.reportId(reportId)
				.memberId(member == null ? null : member.getMemberId())
				.targetType(targetType)
				.targetId(targetId)
				.title(title)
				.reasons(reasons)
				.detail(detail)
				.status(status)
				.answer(answer)
				.answeredBy(answeredBy == null ? null : answeredBy.getMemberId())
				.answeredAt(answeredAt)
				.createdAt(createdAt)
				.memberName(member == null ? null : member.getName())
				.build();
	}
}
