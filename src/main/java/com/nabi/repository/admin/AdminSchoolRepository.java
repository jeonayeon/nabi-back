package com.nabi.repository.admin;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import com.nabi.dto.SchoolDto;
import com.nabi.entity.QSchool;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;

// offset = "몇 개 건너뛸 거냐" 즉, offset = (현재 페이지 - 1) × 페이지 크기 그리고 PageRequest는 Spring Data가 제공하는 페이징 객체인데 이 offset 계산을 편하게 하기 위해 존재


@Repository
public class AdminSchoolRepository {

    @Autowired
    private JPAQueryFactory jpaQueryFactory;

    private static final QSchool school = QSchool.school;
    
    

    // 1. 학교 목록 (페이징)
    public List<SchoolDto> findSchoolListByPaging(String keyword, String address, String schoolLevel, String schoolType, PageRequest pageRequest) {

        return jpaQueryFactory.select(Projections.fields(SchoolDto.class,
                        school.schoolId,
                        school.name,
                        school.address,
                        school.schoolLevel,
                        school.schoolType,
                        school.status,
                        school.updatedAt))
                .from(school)
                .where(
                        keywordContains(keyword),
                        addressContains(address),
                        schoolLevelEq(schoolLevel),
                        schoolTypeEq(schoolType)
                )
                .orderBy(school.schoolId.desc())
                .offset(pageRequest.getOffset())
                .limit(pageRequest.getPageSize())
                .fetch();
    }

    // 2. 조건에 맞는 총 건수
    public Long findSchoolCount(String keyword, String address, String schoolLevel, String schoolType) {

        return jpaQueryFactory.select(school.count())
                .from(school)
                .where(
                        keywordContains(keyword),
                        addressContains(address),
                        schoolLevelEq(schoolLevel),
                        schoolTypeEq(schoolType)
                )
                .fetchOne();
    }

    // --- 동적 필터 ---

    private BooleanExpression keywordContains(String keyword) {
        if (keyword == null || keyword.isBlank()) return null;
        return school.name.contains(keyword);
    }

    private BooleanExpression addressContains(String address) {
        if (address == null || address.isBlank()) return null;
        return school.address.contains(address);
    }

    private BooleanExpression schoolLevelEq(String schoolLevel) {
        if (schoolLevel == null || schoolLevel.isBlank()) return null;
        return school.schoolLevel.eq(schoolLevel);
    }

    private BooleanExpression schoolTypeEq(String schoolType) {
        if (schoolType == null || schoolType.isBlank()) return null;
        return school.schoolType.eq(schoolType);
    }
}