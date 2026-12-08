package com.nabi.repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.persistence.EntityManager;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.nabi.entity.QExamSchedule;
import com.nabi.entity.QExamScheduleSubject;
import com.querydsl.core.Tuple;
import com.querydsl.jpa.impl.JPAQueryFactory;

@Repository
public class PlanMakeQueryRepository {
	
	@Autowired
	private EntityManager entityManager;
	
	@Autowired
	private JPAQueryFactory jpaQueryFactory;

	public List<Map<String, Object>> findExamSubjectScheduleList(Long id) {
		QExamSchedule examSchedule = QExamSchedule.examSchedule;
		QExamScheduleSubject examScheduleSubject = QExamScheduleSubject.examScheduleSubject;
//		List<Map<String, Object>> result = new ArrayList();
		Map<Long, Map<String, Object>> result = new LinkedHashMap<>();
		LocalDate today = LocalDate.now();
		
		List<Tuple> examList = jpaQueryFactory
			.select(
					examSchedule.scheduleId, 
					examSchedule.examName, 
					examSchedule.startDate,
					examSchedule.endDate)
			.from(examSchedule)
			.where(examSchedule.member.memberId.eq(id),
					(examSchedule.startDate.goe(today)),
					(examSchedule.examType.eq("NAESIN")))
			.orderBy(examSchedule.startDate.asc())
			.fetch();
		
		List<Long> ids = new ArrayList<>();
		for(Tuple t : examList) {
			ids.add(t.get(examSchedule.scheduleId));
			Map<String, Object> exam = new HashMap<>();
			exam.put("id", t.get(examSchedule.scheduleId));
			exam.put("name", t.get(examSchedule.examName));
			exam.put("start", t.get(examSchedule.startDate));
			exam.put("end", t.get(examSchedule.endDate));
			exam.put("subjects", new ArrayList<Map<String, Object>>());
			result.put(t.get(examSchedule.scheduleId), exam);
		}
		
		
		
		if (result.isEmpty()) return new ArrayList<>();
		
		List<Tuple> subList = jpaQueryFactory
			.select(examScheduleSubject.examDate,
					examScheduleSubject.subjectName,
					examScheduleSubject.schedule.scheduleId,
					examScheduleSubject.subjectCode.subjectCode)
			.from(examScheduleSubject)
			.where(examScheduleSubject.schedule.scheduleId.in(ids))
			.orderBy(examScheduleSubject.examDate.asc())       
			.fetch();
		
		
//		for(Tuple s : subList) {
//		    for(Map<String, Object> exam : result) {
//		    	if(s.get(examScheduleSubject.schedule.scheduleId).equals(exam.get("id"))) {
//		    		Map<String, Object> subject = new HashMap<>();
//		    		subject.put("subjectName", s.get(examScheduleSubject.subjectName));
//		    		subject.put("examDate", s.get(examScheduleSubject.examDate));	
//		    		List<Map<String, Object>> subjects = (List<Map<String, Object>>) exam.get("subjects");
//		    		subjects.add(subject);
//		    	}
//		    }
//		}
		
		for (Tuple s : subList) {
			Map<String, Object> subject = new HashMap<>();
    		subject.put("subjectName", s.get(examScheduleSubject.subjectName));
    		subject.put("examDate", s.get(examScheduleSubject.examDate));
    		subject.put("subjectCode", s.get(examScheduleSubject.subjectCode.subjectCode));
		    Map<String, Object> exam = result.get(s.get(examScheduleSubject.schedule.scheduleId));
		    ((List<Map<String, Object>>) exam.get("subjects")).add(subject);
		}

		return new ArrayList<>(result.values());
	}

}
