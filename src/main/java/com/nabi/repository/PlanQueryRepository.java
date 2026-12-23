package com.nabi.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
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
import com.nabi.entity.QPlan;
import com.nabi.entity.QPlanSuggestion;
import com.nabi.entity.QStudy;
import com.querydsl.core.Tuple;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import com.querydsl.jpa.impl.JPAUpdateClause;

@Repository
public class PlanQueryRepository {
	
	@Autowired
	private EntityManager entityManager;
	
	@Autowired
	private JPAQueryFactory jpaQueryFactory;

	public List<Map<String, Object>> findExamSubjectScheduleList(Long id) {
		return findExamSubjectScheduleList(id, "NAESIN");
	}
	
	// 1단계 시험 목록: exam_type을 플랜 종류(NAESIN, JEONGSI)로 거른다
	public List<Map<String, Object>> findExamSubjectScheduleList(Long id, String planType) {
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
					(examSchedule.examType.eq(planType)))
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
	
	public Long endPlan(Long memberId, Long planId, String type) {
		QPlan plan = QPlan.plan;
		
		return jpaQueryFactory.update(plan)
		               .set(plan.status, "END")
		               .set(plan.completedAt, LocalDateTime.now())   // [플랜 끝내기] 끝낸 날: 종료 요약의 진행 일수에 쓴다
		               .where(plan.member.memberId.eq(memberId).and(plan.planId.eq(planId)).and(plan.planType.eq(type)))
		               .execute();
	}
	
	/**
	 * 할 일 체크/해제. 뒤집지 않고 화면이 보낸 값(checked)으로 저장한다
	 * (같은 요청이 두 번 와도, 순서가 바뀌어도 결과가 같다)
	 * 로그인한 사람(memberId)의 진행 중(ACTIVE) 플랜(planType)에 있는 활성 할 일만 바뀐다.
	 * 바뀐 줄 수를 돌려준다. 0이면 조건에 맞는 할 일이 없다는 뜻
	 */
	public long setStudyChecked(Long memberId, Long studyId, boolean checked, String planType) {
		QStudy study = QStudy.study;
		QPlan plan = QPlan.plan;
		JPAUpdateClause update = jpaQueryFactory.update(study).set(study.checked, checked);
		if (checked) {
			update.set(study.checkedAt, study.checkedAt.coalesce(LocalDateTime.now()));   // 체크한 시각
		} else {
			update.setNull(study.checkedAt);                    // 해제하면 체크 시각도 지운다
		}
		return update
				.where(study.studyId.eq(studyId),
						study.isActive.isTrue(),
						// 일괄 update에는 조인을 못 써서, 내 진행 중 플랜 id를 서브쿼리로 거른다
						study.plan.planId.in(JPAExpressions.select(plan.planId)
								.from(plan)
								.where(plan.member.memberId.eq(memberId),
										plan.status.eq("ACTIVE"),
										plan.planType.eq(planType))))
				.execute();
	}
	
	/** 할 일 메모 저장: 조건은 체크와 같다(로그인한 사람의 진행 중 플랜, 이 종류, 활성 할 일). 바뀐 줄 수를 돌려준다 */
	public long setStudyMemo(Long memberId, Long studyId, String memo, String planType) {
		QStudy study = QStudy.study;
		QPlan plan = QPlan.plan;
		JPAUpdateClause update = jpaQueryFactory.update(study);
		if (memo == null) {
			update.setNull(study.memo);      // 비우면 null로
		} else {
			update.set(study.memo, memo);
		}
		return update
				.where(study.studyId.eq(studyId),
						study.isActive.isTrue(),
						study.plan.planId.in(JPAExpressions.select(plan.planId)
								.from(plan)
								.where(plan.member.memberId.eq(memberId),
										plan.status.eq("ACTIVE"),
										plan.planType.eq(planType))))
				.execute();
	}

	public Map<String, Object> getTodoDetail(Long memberId, Long studyId, String type) {
		QStudy study = QStudy.study;
		QPlan plan = QPlan.plan;
		QPlanSuggestion suggest = QPlanSuggestion.planSuggestion;

		Tuple t = jpaQueryFactory
				.select(study.studyId,
						study.category,
						study.hasProblem,
						study.subjectPlan.subjectCode.subjectCode,
						study.checked,
						study.title,
						study.estMinutes,
						study.studyDate,
						study.reason,
						study.reasonTags,
						study.steps,
						study.memo,
						suggest.suggestId,
						suggest.originType,
						plan.planId,
						plan.name,
						plan.endDate,
						plan.status)
				.from(study)
				.join(study.plan, plan)
				.leftJoin(study.sourceSuggest, suggest)
				.where(study.studyId.eq(studyId),
						study.isActive.isTrue(),
						plan.member.memberId.eq(memberId),
						plan.planType.eq(type))
				.fetchOne();

		// 없는 할 일, 남의 할 일, 다른 종류 플랜, 플랜에서 뺀 할 일이면 null
		if (t == null) {
			throw new IllegalArgumentException("볼 수 있는 할 일이 아닙니다: " + studyId);
		}

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("studyId", t.get(study.studyId));
		result.put("category", t.get(study.category));
		result.put("hasProblem", t.get(study.hasProblem));
		result.put("subject", t.get(study.subjectPlan.subjectCode.subjectCode));
		result.put("checked", t.get(study.checked));
		result.put("title", t.get(study.title));
		result.put("estMinutes", t.get(study.estMinutes));
		result.put("studyDate", t.get(study.studyDate));
		result.put("reason", t.get(study.reason));
		result.put("reasonTags", t.get(study.reasonTags));
		result.put("steps", t.get(study.steps));
		result.put("memo", t.get(study.memo));
		result.put("sourceSuggestId", t.get(suggest.suggestId));
		result.put("originType", t.get(suggest.originType));
		result.put("planId", t.get(plan.planId));
		result.put("planName", t.get(plan.name));
		result.put("planEndDate", t.get(plan.endDate));
		result.put("planStatus", t.get(plan.status));
		return result;
	}

}
