package com.nabi.repository.jokbo;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import javax.persistence.EntityManager;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.JokboAnswer;
import com.nabi.entity.JokboItem;
import com.nabi.entity.Member;
import com.nabi.entity.QJokbo;
import com.nabi.entity.QJokboAnswer;
import com.nabi.entity.QJokboItem;
import com.nabi.entity.Subject;
import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.NumberExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;

@Repository
public class JokboQueryRepository {
	
	//JPA에서 데이터베이스와 상호작용할 때 사용하는 객체
	// 엔티티 조회, 저장, 수정 등의 작업을 관리하는 객체
	@Autowired
	private EntityManager entityManager;
	// QueryDSL을 사용해 데이터베이스 조회 쿼리를 만들고 실행하는 객체
	@Autowired
	private JPAQueryFactory jpaQueryFactory;
	
	// 족보 목록 검색&페이징 처리
	// 학교, 연도, 타입, 학년, 학기, 과목
	
	public Page<Map<String, Object>> findJokboList(
			Member member,
			boolean mySchool,
			String schoolName,
			Integer year,
			List<String> exam, // ["1-MIDTERM", "2-FINAL"] 학기-종류
			List<Integer> grade, // [1, 2]
			List<String> subject, // ["국어", "수학"]
			Pageable pageable) {
				
		// QueryDSL에서 Jokbo Entity를 조회하기 위한 Q 클래스
		QJokbo jokbo = QJokbo.jokbo; // 족보 테이블을 가리키는 객체
		
        // 검색 조건을 담는 객체
        // 승인된 족보만 조회하도록 기본 조건 설정
		BooleanExpression condition = jokbo.status.eq("APPROVED");

		// 내가 올린 족보는 목록에서 뺌 - 남이 올린 것만 (내 건 "내가 올린 족보" 탭에서 봄)
		condition = condition.and(jokbo.member.memberId.ne(member.getMemberId()));
		
		// 중복 족보 중 가장 오래된 것만 조회
		QJokbo oldJokbo = new QJokbo("oldJokbo");
		
		BooleanExpression duplicateCondition = 
				oldJokbo.school.schoolId.eq(jokbo.school.schoolId)
				.and(oldJokbo.year.eq(jokbo.year))
				.and(oldJokbo.examType.eq(jokbo.examType))
				.and(oldJokbo.semester.eq(jokbo.semester))
				.and(oldJokbo.grade.eq(jokbo.grade))
				.and(oldJokbo.subjectCode.eq(jokbo.subjectCode))
				.and(oldJokbo.status.eq("APPROVED"))
				
				// 내가 올린 족보는 중복 비교에서 제외
				.and(oldJokbo.member.memberId.ne(member.getMemberId()))
				// 더 오래된 족보 있으면 현재 족보 제외
				.and(oldJokbo.createdAt.lt(jokbo.createdAt)
						.or(oldJokbo.createdAt.eq(jokbo.createdAt)
							.and(oldJokbo.jokboId.lt(jokbo.jokboId))));
		
		// 더 오래된 중복 족보 존재하면 현재 족보 제외
		condition = condition.and(
				jpaQueryFactory
					.selectOne()
					.from(oldJokbo)
					.where(duplicateCondition)
					.notExists());
				
		// 내 학교를 선택한 경우
		if(mySchool) {
			// 회원의 학교 정보가 없으면 빈 페이지
			if(member.getSchool() == null) {
				return new PageImpl<>(
					new ArrayList<>(), pageable, 0);
			} 
			// 족보의 학교 id와 로그인 회원 학교 id 같은 자료만 조회
			condition = condition.and(
				jokbo.school.schoolId.eq(
						member.getSchool().getSchoolId()));
		}
		
		// 전체 학교 선택
		else if(schoolName != null && !schoolName.trim().isEmpty()) {
			// 학교 이름에 입력한 검색어가 포함된 자료 조회
			condition = condition.and(
					jokbo.school.name.contains(schoolName.trim()));

		}
		
		// 시험 연도 선택 - 검색 조건 추가
		if(year != null) {
			condition = condition.and(jokbo.year.eq(year));
		}
		
		// 시험 - 고른 것 중 하나라도 맞으면 (학기 AND 종류) OR (학기 AND 종류) ...
		if(exam != null && !exam.isEmpty()) {
			BooleanExpression examCond = null;
			for(String e : exam) { 
				String[] p = e.split("-"); // "1-MIDTERM" → ["1", "MIDTERM"]
				if(p.length != 2) continue; // 모양이 이상하면 건너뜀
				BooleanExpression one = jokbo.semester.eq(Integer.valueOf(p[0]))
						.and(jokbo.examType.eq(p[1]));
				examCond = (examCond == null) ? one : examCond.or(one);				
			}
			if(examCond != null) condition = condition.and(examCond);
		}
		
		// 학년 - 고른 학년 중 하나 (IN)
		if(grade != null && !grade.isEmpty()) {
			condition = condition.and(jokbo.grade.in(grade));
		}		
		
		// 과목 - 고른 과목 중 하나 (IN)
		if(subject != null && !subject.isEmpty()) {
			condition = condition.and(jokbo.subject.in(subject));
		}		
		
		// 로그인 회원의 학교 id
		Long mySchoolId = member.getSchool() == null
				? null : member.getSchool().getSchoolId();
		
        // 현재 페이지에 보여줄 족보 목록 조회
        // Tuple은 여러 컬럼을 선택해서 가져온 결과를 담는 객체
		List<Tuple> tupleList = jpaQueryFactory
				.select(
					jokbo.jokboId,
					jokbo.examType,
					jokbo.grade,
					jokbo.price,
					jokbo.semester,
					jokbo.year,
					jokbo.createdAt,
					jokbo.hasAnswer,
					jokbo.hasGrading,
					jokbo.school.name,
					jokbo.subject,
					jokbo.school.schoolId,
					jokbo.fileName					
				)
				.from(jokbo)
				.where(condition) // 위에서 만든 검색 조건 적용
				.orderBy(jokbo.createdAt.desc()) // 최근 등록한 족보부터 정렬
				.offset(pageable.getOffset()) // Pageable에서 현재 페이지의 시작 위치 가져오기
				.limit(pageable.getPageSize()) // 한 페이지에서 조회할 데이터 개수
				.fetch(); // 쿼리 실행
				
		
		// 이번 페이지 족보들의 문항 수를 유형별로 한 번에 세기
		// 족보마다 따로 세면 쿼리가 5번 나가니까, IN + GROUP BY로 1번만
		QJokboItem jokboItem = QJokboItem.jokboItem;
		// 같은 객체로 select·get 해야 값이 꺼내짐
		NumberExpression<Long> itemCount = jokboItem.count();
		
		List<Long> ids = tupleList
				.stream()
				.map(t -> t.get(jokbo.jokboId))
				.collect(Collectors.toList());
		
		// { 족보id : { 문항유형 : 개수 } } 
		Map<Long, Map<String, Long>> countMap = new HashMap<>();
		if(!ids.isEmpty()) {
			List<Tuple> countList = jpaQueryFactory
					.select(jokboItem.jokbo.jokboId, jokboItem.itemType, itemCount)
					.from(jokboItem)
					.where(jokboItem.jokbo.jokboId.in(ids))
					.groupBy(jokboItem.jokbo.jokboId, jokboItem.itemType)
					.fetch();
		
			for(Tuple t : countList) {
				countMap.computeIfAbsent(t.get(jokboItem.jokbo.jokboId), k -> new HashMap<>())
				.put(t.get(jokboItem.itemType), t.get(itemCount));
			}
		}
		
		// 조회한 Tuple을 React에서 사용하기 편하도록 Map으로 변환
		List<Map<String, Object>> list = new ArrayList<>();
		for(Tuple tuple : tupleList) {
			Map<String, Object> map = new HashMap<>();
			
			// 각 컬럼의 값을 꺼내 map에 저장
			map.put("jokboId", tuple.get(jokbo.jokboId));
			map.put("examType", tuple.get(jokbo.examType));
			map.put("grade", tuple.get(jokbo.grade));
			map.put("price", tuple.get(jokbo.price));
			map.put("semester", tuple.get(jokbo.semester));
			map.put("year", tuple.get(jokbo.year));
			map.put("createdAt", tuple.get(jokbo.createdAt));
			map.put("hasAnswer", tuple.get(jokbo.hasAnswer));
			map.put("hasGrading", tuple.get(jokbo.hasGrading));
			map.put("schoolName", tuple.get(jokbo.school.name));
			map.put("subject", tuple.get(jokbo.subject));
			map.put("mySchool", mySchoolId != null && mySchoolId.equals(tuple.get(jokbo.school.schoolId)));
			// 문항수
			Map<String, Long> cnt = countMap.getOrDefault(tuple.get(jokbo.jokboId), new HashMap<>());
			map.put("choiceCount", cnt.getOrDefault("CHOICE", 0L)); // 객관식
			map.put("essayCount", cnt.getOrDefault("ESSAY", 0L));   // 서술형
			// 쪽수
			map.put("pageCount", pageCount(tuple.get(jokbo.fileName)));
			
			list.add(map);
		}
		
		// 검색 조건에 해당하는 전체 족보 개수 조 회
		// 현재 페이지 개수 아님, 전체 검색 결과 개수
		Long totalCount = jpaQueryFactory
				.select(jokbo.count())
				.from(jokbo)
				.where(condition)
				.fetchOne();
		
		// PageImpl을 이용해 조회 결과를 Page 객체로 변환
        // list       : 현재 페이지의 족보 목록
        // pageable   : 현재 페이지 번호와 페이지 크기
        // totalCount : 검색 조건에 맞는 전체 족보 개수		
        // Page로 반환하면 전체 페이지 수, 현재 페이지 번호,
        // 다음 페이지 존재 여부 등을 사용할 수 있음
		return new PageImpl<>(
				list, pageable, totalCount == null ? 0 : totalCount);
	}
	
	// file_name JSON 배열 → 쪽 수 (["a.jpg","b.jpg"] → 2)
	private int pageCount(String fileName) {
		if(fileName == null || fileName.isEmpty()) return 0;
		try {
			return new ObjectMapper().readTree(fileName).size();
		} catch (Exception e) {
			return 0; // JSON이 깨져 있으면 0장으로
		}
	}	
	
	
	// 경향 - 우리 학교 · 과목(· 학년 · 시험)의 승인된 족보 문항
	// fetchJoin - 문항마다 족보를 따로 조회하지 않게 한 번에 같이 가져옴
	public List<JokboItem> findTrendItems(Long schoolId, Subject subject, Integer grade, Integer semester, String examType) {
		QJokbo jokbo = QJokbo.jokbo;
		QJokboItem jokboItem = QJokboItem.jokboItem;

		return jpaQueryFactory
				.selectFrom(jokboItem)
				.join(jokboItem.jokbo, jokbo).fetchJoin()
				.where(trendCondition(jokbo, schoolId, subject, grade, semester, examType))
				.fetch();
	}
	
	// 경향 - 같은 범위의 학생 답 (채점된 것만 - 오답률 계산용)
	public List<JokboAnswer> findTrendAnswers(Long schoolId, Subject subject, Integer grade, Integer semester, String examType) {
		QJokbo jokbo = QJokbo.jokbo;
		QJokboItem jokboItem = QJokboItem.jokboItem;
		QJokboAnswer jokboAnswer = QJokboAnswer.jokboAnswer;

		return jpaQueryFactory
				.selectFrom(jokboAnswer)
				.join(jokboAnswer.item, jokboItem).fetchJoin()
				.join(jokboAnswer.jokbo, jokbo).fetchJoin()
				.where(trendCondition(jokbo, schoolId, subject, grade, semester, examType)
						.and(jokboAnswer.isCorrect.isNotNull()))
				.fetch();
	}
	
	// 경향 공통 조건 - 승인 + 우리 학교 + 과목, 학년 · 학기 · 시험 종류는 골랐을 때만
	private BooleanExpression trendCondition(QJokbo jokbo, Long schoolId, Subject subject,
			Integer grade, Integer semester, String examType) {
		BooleanExpression condition = jokbo.status.eq("APPROVED")
				.and(jokbo.school.schoolId.eq(schoolId))
				.and(jokbo.subjectCode.eq(subject));
		if(grade != null) condition = condition.and(jokbo.grade.eq(grade));
		if(semester != null) condition = condition.and(jokbo.semester.eq(semester));
		if(examType != null) condition = condition.and(jokbo.examType.eq(examType));
		return condition;
	}
	
	
	
	
	
	
	
	
	
	
	
	
}