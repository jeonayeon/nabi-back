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
import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.ConsultDto;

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
@Table(name = "consult")
public class Consult {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "consult_id", nullable = false)
	private Long consultId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "type", length = 10, nullable = false)
	private String type;

	@Column(name = "tracks", columnDefinition = "JSON")
	private String tracks;

	@Column(name = "title", length = 200, nullable = false)
	private String title;

	@ColumnDefault("0")
	@Column(name = "turn_cnt", nullable = false)
	private Integer turnCnt;

	@Column(name = "ended_at")
	private LocalDateTime endedAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (turnCnt == null) turnCnt = 0;
	}

	public ConsultDto toDto() {
		return ConsultDto.builder()
				.consultId(consultId)
				.memberId(member == null ? null : member.getMemberId())
				.type(type)
				.tracks(tracks)
				.title(title)
				.turnCnt(turnCnt)
				.endedAt(endedAt)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}
