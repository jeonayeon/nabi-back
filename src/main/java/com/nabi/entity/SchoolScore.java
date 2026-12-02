package com.nabi.entity;

import java.math.BigDecimal;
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
import org.hibernate.annotations.UpdateTimestamp;

import com.nabi.dto.SchoolScoreDto;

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
@Table(name = "school_score")
public class SchoolScore {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "score_id", nullable = false)
	private Long scoreId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "school_level", length = 10, nullable = false)
	private String schoolLevel;

	@Column(name = "school_grade", nullable = false, columnDefinition = "TINYINT")
	private Integer schoolGrade;

	@Column(name = "semester", nullable = false, columnDefinition = "TINYINT")
	private Integer semester;

	@Column(name = "avg_grade", precision = 4, scale = 2)
	private BigDecimal avgGrade;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	public SchoolScoreDto toDto() {
		return SchoolScoreDto.builder()
				.scoreId(scoreId)
				.memberId(member == null ? null : member.getMemberId())
				.schoolLevel(schoolLevel)
				.schoolGrade(schoolGrade)
				.semester(semester)
				.avgGrade(avgGrade)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}
