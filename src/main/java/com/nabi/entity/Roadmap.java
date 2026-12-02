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

import com.nabi.dto.RoadmapDto;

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
@Table(name = "roadmap")
public class Roadmap {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "roadmap_id", nullable = false)
	private Long roadmapId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "type", length = 10, nullable = false)
	private String type;

	@ColumnDefault("true")
	@Column(name = "is_current", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean isCurrent;

	@Column(name = "target_text", length = 300)
	private String targetText;

	@Column(name = "content", nullable = false, columnDefinition = "JSON")
	private String content;

	@Column(name = "current_type", insertable = false, updatable = false, columnDefinition = "VARCHAR(10) GENERATED ALWAYS AS (CASE WHEN is_current=1 THEN type ELSE NULL END) STORED")
	private String currentType;

	@Column(name = "consult_ids", nullable = false, columnDefinition = "JSON")
	private String consultIds;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (isCurrent == null) isCurrent = true;
	}

	public RoadmapDto toDto() {
		return RoadmapDto.builder()
				.roadmapId(roadmapId)
				.memberId(member == null ? null : member.getMemberId())
				.type(type)
				.isCurrent(isCurrent)
				.targetText(targetText)
				.content(content)
				.currentType(currentType)
				.consultIds(consultIds)
				.createdAt(createdAt)
				.build();
	}
}
