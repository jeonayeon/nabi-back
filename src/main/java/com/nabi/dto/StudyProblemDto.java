package com.nabi.dto;

import com.nabi.entity.Question;
import com.nabi.entity.Study;
import com.nabi.entity.StudyProblem;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudyProblemDto {
	private Long studyProblemId;
	private Long studyId;
	private Long questionId;
	private Integer problemNo;
	private String passage;
	private String stem;
	private String choices;
	private Integer correctChoice;
	private String explanation;
	private String category;
	private String unitName;
	private String tip;
	private String hint1;
	private String hint2;
	private String hint3;
	private String origin;
	private Long sourceProblemId;

	public StudyProblem toEntity() {
		return StudyProblem.builder()
				.studyProblemId(studyProblemId)
				.study(studyId == null ? null : Study.builder().studyId(studyId).build())
				.question(questionId == null ? null : Question.builder().questionId(questionId).build())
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
				.sourceProblem(sourceProblemId == null ? null : StudyProblem.builder().studyProblemId(sourceProblemId).build())
				.build();
	}
}
