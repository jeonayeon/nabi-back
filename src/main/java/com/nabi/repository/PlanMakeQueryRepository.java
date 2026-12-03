package com.nabi.repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.persistence.EntityManager;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.nabi.entity.QExamSchedule;
import com.nabi.entity.QExamScheduleSubject;
import com.querydsl.core.Tuple;
import com.querydsl.jpa.JPQLQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;

@Repository
public class PlanMakeQueryRepository {
	
	@Autowired
	private EntityManager entityManager;
	
	@Autowired
	private JPAQueryFactory jpaQueryFactory;
	
	public Map<String, List<Map<String, Object>>> findExamSubjectScheduleList(Long id) {
		QExamSchedule examSchedule = QExamSchedule.examSchedule;
		QExamScheduleSubject examScheduleSubject = QExamScheduleSubject.examScheduleSubject;
		Map<String, List<Map<String, Object>>> result = new HashMap<>();
		LocalDate today = LocalDate.now();
		
		List<Tuple> examList = jpaQueryFactory
			.select(
					examSchedule.scheduleId, 
					examSchedule.examName, 
					examSchedule.startDate,
					examSchedule.endDate)
			.from(examSchedule)
			.where(examSchedule.member.memberId.eq(id),
					(examSchedule.endDate.goe(today)),
					(examSchedule.examType.eq("NAESIN")))
			.fetch();
		System.out.println(examList);
		
		for(Tuple t : examList) {
			Long tid = t.get(examSchedule.scheduleId);
			List<Tuple> subjectList = jpaQueryFactory
				.select(
						)
				.from(examScheduleSubject)
				.where(examScheduleSubject.schedule.scheduleId.eq(tid))
				.fetch();
		}

		return result;
	}
}
