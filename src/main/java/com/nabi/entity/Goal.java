package com.nabi.entity;

import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.GoalDto;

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
@Table(name = "goal")
public class Goal {

	@Id
	@Column(name = "member_id", nullable = false)
	private Long memberId;

	// PK 가 곧 FK 인 1:1 관계. FK 제약 생성과 save() 를 위해 ManyToOne 으로 매핑
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", insertable = false, updatable = false)
	private Member member;

	@Column(name = "tracks", columnDefinition = "JSON")
	private String tracks;

	@Column(name = "fields", columnDefinition = "JSON")
	private String fields;

	@Column(name = "career", length = 200)
	private String career;

	@Column(name = "univ", columnDefinition = "JSON")
	private String univ;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	public GoalDto toDto() {
		return GoalDto.builder()
				.memberId(memberId)
				.tracks(tracks)
				.fields(fields)
				.career(career)
				.univ(univ)
				.updatedAt(updatedAt)
				.build();
	}
}
