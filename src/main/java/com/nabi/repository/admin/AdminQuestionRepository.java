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
								.orderBy(question.questionId.desc())
								.offset(pageRequest.getOffset())
								.limit(pageRequest.getPageSize())
								.fetch();
	}
	
	// 2. 조건에 맞는 총 건수
	public Long findQuestionCount(String keyword, String schoolLevel, Integer gradeLevel, String subjectName, String reviewStatus) {
		
		return jpaQueryFactory.select(question.count())
					.from(question)
					.leftJoin(question.school, school)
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
	    return question.gradeLevel.eq(gradeLevel);
	}
	
	private BooleanExpression schoolLevelEq(String schoolLevel) {
	    if (schoolLevel == null || schoolLevel.isBlank()) return null;
	    return school.schoolLevel.eq(schoolLevel);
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
