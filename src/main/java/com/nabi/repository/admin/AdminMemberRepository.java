package com.nabi.repository.admin;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import com.nabi.dto.MemberDto;
import com.nabi.entity.QMember;
import com.nabi.entity.QMembership;
import com.nabi.entity.QMembershipUser;
import com.nabi.entity.QSchool;
import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;




// keyword/schoolLevel/membership/status 같은 동적 필터 조건이 여러 개 조합되니까, 이런 경우엔 interface 하나로 다 커버하기 어려워서 QueryDSL로 직접 짠 거



@Repository
public class AdminMemberRepository {

	@Autowired
	private JPAQueryFactory jpaQueryFactory;

	private static final QMember member = QMember.member;
	private static final QSchool school = QSchool.school;
	private static final QMembershipUser membershipUser = QMembershipUser.membershipUser;
	private static final QMembership membershipEntity = QMembership.membership;

	// 1. 전체 회원 목록 (페이징 처리 포함)
	public List<MemberDto> findMemberListByPaging(String keyword, String schoolLevel, String membership, String status, PageRequest pageRequest) throws Exception {

		return jpaQueryFactory.select(Projections.fields(MemberDto.class,
															member.memberId,
															member.name,
															member.email,
															school.name.as("schoolName"),
															membershipEntity.type.as("membership"),
															member.createdAt,
															member.status))
				.from(member)
				.leftJoin(member.school, school)
				.leftJoin(membershipUser).on(membershipUser.member.eq(member).and(membershipUser.status.eq("ACTIVE")))
				.leftJoin(membershipEntity).on(membershipUser.membership.eq(membershipEntity))
				.where(
						keywordContains(keyword),
						schoolLevelEq(schoolLevel),
						membershipEq(membership),
						statusEq(status)
				)
				.orderBy(member.memberId.desc())
				.offset(pageRequest.getOffset())
				.limit(pageRequest.getPageSize())
				.fetch();
	}

	// 2. 조건에 맞는 전체 건수 (페이징 계산용)
	public Long findMemberCount(String keyword, String schoolLevel, String membership, String status) throws Exception {

		return jpaQueryFactory.select(member.count())
				.from(member)
				.leftJoin(member.school, school)
				.leftJoin(membershipUser).on(membershipUser.member.eq(member).and(membershipUser.status.eq("ACTIVE")))
				.leftJoin(membershipEntity).on(membershipUser.membership.eq(membershipEntity))
				.where(
						keywordContains(keyword),
						schoolLevelEq(schoolLevel),
						membershipEq(membership),
						statusEq(status)
				)
				.fetchOne();
	}

	private BooleanExpression keywordContains(String keyword) {
		if (keyword == null || keyword.isBlank()) return null;
		return member.name.contains(keyword).or(member.email.contains(keyword));
	}

	private BooleanExpression schoolLevelEq(String schoolLevel) {
		if (schoolLevel == null || schoolLevel.isBlank()) return null;
		return member.schoolLevel.eq(schoolLevel);
	}

	private BooleanExpression statusEq(String status) {
		if (status == null || status.isBlank()) return null;
		return member.status.eq(status);
	}

	private BooleanExpression membershipEq(String membership) {
		if (membership == null || membership.isBlank()) return null;
		return membershipEntity.type.eq(membership);
	}
}