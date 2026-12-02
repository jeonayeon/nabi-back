package com.nabi.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.PrePersist;
import javax.persistence.Table;

import org.hibernate.annotations.ColumnDefault;

import com.nabi.dto.GuideSettingDto;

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
@Table(name = "guide_setting")
@IdClass(GuideSettingId.class)
public class GuideSetting {

	@Id
	@Column(name = "member_id", nullable = false)
	private Long memberId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", insertable = false, updatable = false)
	private Member member;

	@Id
	@Column(name = "page_key", length = 100, nullable = false)
	private String pageKey;

	@ColumnDefault("false")
	@Column(name = "hidden", nullable = false, columnDefinition = "BOOLEAN")
	private Boolean hidden;

	// DB 기본값(DEFAULT)과 같은 값을 저장 직전에 채움. 비워 둔 채 저장해도 NOT NULL 오류가 나지 않음
	@PrePersist
	public void prePersist() {
		if (hidden == null) hidden = false;
	}

	public GuideSettingDto toDto() {
		return GuideSettingDto.builder()
				.memberId(memberId)
				.pageKey(pageKey)
				.hidden(hidden)
				.build();
	}
}
