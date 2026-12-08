package com.nabi.dto;

import java.math.BigDecimal;

import com.nabi.entity.Member;
import com.nabi.entity.SchoolScore;
import com.nabi.entity.SchoolScoreSubject;
import com.nabi.entity.Subject;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SchoolScoreSubjectDto {
	private Long subjectScoreId;
	private Long memberId;
	private Long scoreId;
	private String subjectCode;
	private Integer schoolGrade;
	private Integer semester;
	private String subject;
	private String subjectType;
	private Integer credit;
	private BigDecimal rawScore;
	private BigDecimal subjectAvg;
	private String achievement;
	private Integer rankGrade;
	private Integer studentCnt;

	public SchoolScoreSubject toEntity() {
		return SchoolScoreSubject.builder()
				.subjectScoreId(subjectScoreId)
				.member(memberId == null ? null : Member.builder().memberId(memberId).build())
				.schoolScore(scoreId == null ? null : SchoolScore.builder().scoreId(scoreId).build())
				.subjectCode(subjectCode == null ? null : Subject.builder().subjectCode(subjectCode).build())
				.schoolGrade(schoolGrade)
				.semester(semester)
				.subject(subject)
				.subjectType(subjectType)
				.credit(credit)
				.rawScore(rawScore)
				.subjectAvg(subjectAvg)
				.achievement(achievement)
				.rankGrade(rankGrade)
				.studentCnt(studentCnt)
				.build();
	}
}
