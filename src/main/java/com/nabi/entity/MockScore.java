package com.nabi.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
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

import com.nabi.dto.MockScoreDto;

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
@Table(name = "mock_score")
public class MockScore {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "mock_id", nullable = false)
	private Long mockId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "school_grade", nullable = false, columnDefinition = "TINYINT")
	private Integer schoolGrade;
	
	@Column(name = "exam_kind", length = 10, nullable = false)
	private String examKind; // MOCK / SUNEUNG
	
	@Column(name = "exam_name", length = 100, nullable = false)
	private String examName;

	@Column(name = "exam_date", nullable = false)
	private LocalDate examDate;

	@Column(name = "exam_org", length = 30)
	private String examOrg;

	@Column(name = "avg_grade", precision = 4, scale = 2)
	private BigDecimal avgGrade;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at")
	private LocalDateTime updatedAt;

	public MockScoreDto toDto() {
		return MockScoreDto.builder()
				.mockId(mockId)
				.memberId(member == null ? null : member.getMemberId())
				.schoolGrade(schoolGrade)
				.examKind(examKind)
				.examName(examName)
				.examDate(examDate)
				.examOrg(examOrg)
				.avgGrade(avgGrade)
				.createdAt(createdAt)
				.updatedAt(updatedAt)
				.build();
	}
}