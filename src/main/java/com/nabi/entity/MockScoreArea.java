package com.nabi.entity;

import java.time.LocalDate;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import com.nabi.dto.MockScoreAreaDto;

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
@Table(name = "mock_score_area")
public class MockScoreArea {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "area_score_id", nullable = false)
	private Long areaScoreId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "mock_id", nullable = false)
	private MockScore mock;

	@Column(name = "area", length = 20, nullable = false)
	private String area;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "subject_code")
	private Subject subjectCode;

	@Column(name = "elective", length = 50)
	private String elective;

	@Column(name = "exam_name", length = 100, nullable = false)
	private String examName;

	@Column(name = "exam_date", nullable = false)
	private LocalDate examDate;

	@Column(name = "org", length = 30)
	private String org;

	@Column(name = "raw_score")
	private Integer rawScore;

	@Column(name = "std_score")
	private Integer stdScore;

	@Column(name = "percentile")
	private Integer percentile;

	@Column(name = "grade", columnDefinition = "TINYINT")
	private Integer grade;

	public MockScoreAreaDto toDto() {
		return MockScoreAreaDto.builder()
				.areaScoreId(areaScoreId)
				.memberId(member == null ? null : member.getMemberId())
				.mockId(mock == null ? null : mock.getMockId())
				.area(area)
				.subjectCode(subjectCode == null ? null : subjectCode.getSubjectCode())
				.elective(elective)
				.examName(examName)
				.examDate(examDate)
				.org(org)
				.rawScore(rawScore)
				.stdScore(stdScore)
				.percentile(percentile)
				.grade(grade)
				.build();
	}
}
