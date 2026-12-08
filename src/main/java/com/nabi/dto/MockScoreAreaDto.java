package com.nabi.dto;

import java.time.LocalDate;

import com.nabi.entity.Member;
import com.nabi.entity.MockScore;
import com.nabi.entity.MockScoreArea;
import com.nabi.entity.Subject;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MockScoreAreaDto {
	private Long areaScoreId;
	private Long memberId;
	private Long mockId;
	private Integer schoolGrade;
	private String examKind;
	private String area;
	private String subjectCode;
	private String elective;
	private String examName;
	private LocalDate examDate;
	private String org;
	private Integer rawScore;
	private Integer stdScore;
	private Integer percentile;
	private Integer grade;

	public MockScoreArea toEntity() {
		return MockScoreArea.builder()
				.areaScoreId(areaScoreId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.mock(mockId == null ? null : MockScore.builder().mockId(mockId).build())
				.area(area)
				.subjectCode(subjectCode == null ? null : Subject.builder().subjectCode(subjectCode).build())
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