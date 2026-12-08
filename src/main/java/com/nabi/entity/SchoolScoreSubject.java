package com.nabi.entity;

import java.math.BigDecimal;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import com.nabi.dto.SchoolScoreSubjectDto;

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
@Table(name = "school_score_subject")
public class SchoolScoreSubject {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "subject_score_id", nullable = false)
	private Long subjectScoreId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "score_id")
	private SchoolScore schoolScore;
	
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "subject_code")
	private Subject subjectCode;

	@Column(name = "school_grade", nullable = false, columnDefinition = "TINYINT")
	private Integer schoolGrade;

	@Column(name = "semester", nullable = false, columnDefinition = "TINYINT")
	private Integer semester;

	@Column(name = "subject", length = 100, nullable = false)
	private String subject;

	@Column(name = "subject_type", length = 20)
	private String subjectType;

	@Column(name = "credit")
	private Integer credit;

	@Column(name = "raw_score", precision = 5, scale = 1)
	private BigDecimal rawScore;

	@Column(name = "subject_avg", precision = 5, scale = 1)
	private BigDecimal subjectAvg;

	@Column(name = "achievement", length = 2)
	private String achievement;

	@Column(name = "rank_grade", columnDefinition = "TINYINT")
	private Integer rankGrade;

	@Column(name = "student_cnt")
	private Integer studentCnt;

	public SchoolScoreSubjectDto toDto() {
		return SchoolScoreSubjectDto.builder()
				.subjectScoreId(subjectScoreId)
				.memberId(member == null ? null : member.getMemberId())
				.scoreId(schoolScore == null ? null : schoolScore.getScoreId())
				.subjectCode(subjectCode == null ? null : subjectCode.getSubjectCode())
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
