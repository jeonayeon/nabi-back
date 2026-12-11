package com.nabi.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import com.nabi.dto.StudyProblemDto;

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
@Table(name = "study_problem")
public class StudyProblem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "study_problem_id", nullable = false)
	private Long studyProblemId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "study_id", nullable = false)
	private Study study;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "question_id")
	private Question question;

	@Column(name = "problem_no", nullable = false)
	private Integer problemNo;

	@Column(name = "passage", columnDefinition = "LONGTEXT")
	private String passage;

	@Column(name = "stem", nullable = false, columnDefinition = "TEXT")
	private String stem;

	@Column(name = "choices", nullable = false, columnDefinition = "JSON")
	private String choices;

	@Column(name = "correct_choice", nullable = false, columnDefinition = "TINYINT")
	private Integer correctChoice;

	@Column(name = "explanation", columnDefinition = "JSON")
	private String explanation;

	@Column(name = "category", length = 30)
	private String category;

	// 학습 단원 (팀원 채점과 같은 분류 방식, 예: "이차방정식 - 인수분해"). 오답노트 unit_name으로 옮긴다
	@Column(name = "unit_name", length = 200)
	private String unitName;

	@Column(name = "tip", columnDefinition = "TEXT")
	private String tip;

	@Column(name = "hint1", columnDefinition = "TEXT")
	private String hint1;

	@Column(name = "hint2", columnDefinition = "TEXT")
	private String hint2;

	@Column(name = "hint3", columnDefinition = "TEXT")
	private String hint3;

	@Column(name = "origin", length = 20, nullable = false)
	private String origin;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "source_problem_id")
	private StudyProblem sourceProblem;

	public StudyProblemDto toDto() {
		return StudyProblemDto.builder()
				.studyProblemId(studyProblemId)
				.studyId(study == null ? null : study.getStudyId())
				.questionId(question == null ? null : question.getQuestionId())
				.problemNo(problemNo)
				.passage(passage)
				.stem(stem)
				.choices(choices)
				.correctChoice(correctChoice)
				.explanation(explanation)
				.category(category)
				.unitName(unitName)
				.tip(tip)
				.hint1(hint1)
				.hint2(hint2)
				.hint3(hint3)
				.origin(origin)
				.sourceProblemId(sourceProblem == null ? null : sourceProblem.getStudyProblemId())
				.build();
	}
}
