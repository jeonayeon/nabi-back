package com.nabi.repository.admin;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import com.nabi.dto.QuestionDto;
import com.nabi.entity.QQuestion;
import com.nabi.entity.QSchool;
import com.nabi.entity.QSubject;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.CaseBuilder;
import com.querydsl.jpa.impl.JPAQueryFactory;




@Repository
public class AdminQuestionRepository {
	
	@Autowired
	private JPAQueryFactory jpaQueryFactory;
	
	private static final QQuestion question = QQuestion.question;
	private static final QSchool school = QSchool.school;
	private static final QSubject subject = QSubject.subject;
	
	
	// 1. 문제 DB 목록 (페이징)
	public List<QuestionDto> findQuestionListByPaging(String keyword, String schoolLevel, Integer gradeLevel, String subjectName, String reviewStatus, PageRequest pageRequest) {
		
		return jpaQueryFactory.select(Projections.fields(QuestionDto.class, 
										question.questionId,
										question.title,
										school.name.as("schoolName"),
										school.schoolLevel.as("schoolLevel"),
										question.gradeLevel,
										subject.name.as("subjectName"),
										question.unitName,
										question.createdAt,
										question.reviewStatus))
								.from(question)
								.leftJoin(question.school, school)
								.leftJoin(question.subjectCode, subject)
								.where(
										keywordContains(keyword),
										schoolLevelEq(schoolLevel),
										gradeLevelEq(gradeLevel),
										subjectCodeEq(subjectName),
										reviewStatusEq(reviewStatus)
								)
								// 검수 대기 문제를 맨 위로, 그다음 최신순
								.orderBy(new CaseBuilder().when(question.reviewStatus.eq("PENDING")).then(0).otherwise(1).asc(),
										question.questionId.desc())
								.offset(pageRequest.getOffset())
								.limit(pageRequest.getPageSize())
								.fetch();
	}
	
	// 2. 조건에 맞는 총 건수
	public Long findQuestionCount(String keyword, String schoolLevel, Integer gradeLevel, String subjectName, String reviewStatus) {
		
		return jpaQueryFactory.select(question.count())
					.from(question)
					.leftJoin(question.school, school)
					.leftJoin(question.subjectCode, subject) // 과목 필터에서 subject를 쓰므로 조인 필요
					.where(
							keywordContains(keyword),
							schoolLevelEq(schoolLevel),
							gradeLevelEq(gradeLevel),
							subjectCodeEq(subjectName),
							reviewStatusEq(reviewStatus)	
					)
					.fetchOne();
	}
	
    // --- 동적 필터 ---
	// --- 동적 필터 ---

	private BooleanExpression keywordContains(String keyword) {
	    if (keyword == null || keyword.isBlank()) return null;
	    return question.title.contains(keyword);
	}

	private BooleanExpression gradeLevelEq(Integer gradeLevel) {
	    if (gradeLevel == null) return null;
	    // 1학년 = 1(학교 문제), 7(중1), 10(고1)
	    return question.gradeLevel.in(gradeLevel, gradeLevel + 6, gradeLevel + 9);
	}
	
	private BooleanExpression schoolLevelEq(String schoolLevel) {
	    if (schoolLevel == null || schoolLevel.isBlank()) return null;
	    // 학교가 없는 레벨테스트 문제는 학년 값으로 중/고 구분 (7~9 중학교, 10~12 고등학교)
	    int from = "HIGH".equals(schoolLevel) ? 10 : 7;
	    return school.schoolLevel.eq(schoolLevel)
	            .or(question.school.isNull().and(question.gradeLevel.between(from, from + 2)));
	}

	private BooleanExpression subjectCodeEq(String subjectCode) {
	    if (subjectCode == null || subjectCode.isBlank()) return null;
	    return subject.subjectCode.eq(subjectCode);
	}

	private BooleanExpression reviewStatusEq(String reviewStatus) {
	    if (reviewStatus == null || reviewStatus.isBlank()) return null;
	    return question.reviewStatus.eq(reviewStatus);
	}

}
