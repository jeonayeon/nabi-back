package com.nabi.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.dto.PlanDto;
import com.nabi.entity.Plan;
import com.nabi.entity.Study;
import com.nabi.repository.PlanRepository;
import com.nabi.repository.PlanWeekCheckRepository;
import com.nabi.repository.StudyRepository;

@Service
public class PlanServiceImpl implements PlanService {
	
	@Autowired
	private PlanWeekCheckRepository planWeekCheckRepository;
	
	@Autowired
	private PlanRepository planRepository;
	
	@Autowired
	private StudyRepository studyRepository;
	
	
	

	@Transactional(readOnly = true)
	@Override
	public Map<String, Object> week(Long memberId, String type, LocalDate date) throws Exception {
		Map<String, Object> result = new LinkedHashMap<>();
		if (type.equals("NAESIN")) {
			PlanDto naesinPlan = planRepository.selectNaesinActivePlan(memberId)
					.orElseThrow(() -> new Exception("내신플랜 조회 오류"))
					.toDto();
			result.put("planName", naesinPlan.getName());
			result.put("planStartDate", naesinPlan.getStartDate());
			result.put("planEndDate", naesinPlan.getEndDate());

			result.put("isWeekCheck",
					planWeekCheckRepository.existsByPlan_PlanIdAndStatus(naesinPlan.getPlanId(), "PENDING"));

			// 지난 플랜: 제목과 기간만
			List<Map<String, Object>> pastPlanList = new ArrayList<>();
			for (Plan p : planRepository.findByMember_MemberIdAndPlanTypeAndStatusNotOrderByStartDateDesc(memberId, "NAESIN", "ACTIVE")) {
				Map<String, Object> one = new LinkedHashMap<>();
				one.put("planId", p.getPlanId());
				one.put("name", p.getName());
				one.put("startDate", p.getStartDate());
				one.put("endDate", p.getEndDate());
				pastPlanList.add(one);
			}
			result.put("pastPlanList", pastPlanList);

			// 과목 플랜 id → 과목 코드 (없는 과목은 넣지 않는다)
			Map<Long, String> subjectOf = new HashMap<>();
			if (naesinPlan.getKorSubjectPlanId() != null) subjectOf.put(naesinPlan.getKorSubjectPlanId(), "KOR");
			if (naesinPlan.getEngSubjectPlanId() != null) subjectOf.put(naesinPlan.getEngSubjectPlanId(), "ENG");
			if (naesinPlan.getMathSubjectPlanId() != null) subjectOf.put(naesinPlan.getMathSubjectPlanId(), "MATH");

			// 이번주 할 일: 월~일, 플랜 id로 조회
			LocalDate monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
			LocalDate sunday = date.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
			List<Map<String, Object>> studyList = new ArrayList<>();
			for (Study s : studyRepository.findByPlan_PlanIdAndIsActiveTrueAndStudyDateBetweenOrderByStudyDateAscStudyIdAsc(
					naesinPlan.getPlanId(), monday, sunday)) {
				Map<String, Object> one = new LinkedHashMap<>();
				one.put("studyId", s.getStudyId());
				one.put("subject", subjectOf.get(s.getSubjectPlan().getSubjectPlanId()));
				one.put("category", s.getCategory());
				one.put("title", s.getTitle());
				one.put("studyDate", s.getStudyDate());
				one.put("estMinutes", s.getEstMinutes());
				one.put("checked", s.getChecked());
				studyList.add(one);
			}
			result.put("weekStart", monday);
			result.put("weekEnd", sunday);
			result.put("studyList", studyList);
		} else if (type.equals("JEONGSI")) {
			// 정시는 아직
		}
		return result;
	}




	@Override
	public boolean isActive(Long memberId, String type) {
		if (!type.equals("NAESIN") && !type.equals("JEONGSI")) {
			throw new IllegalArgumentException("플랜 타입이 올바르지 않습니다: " + type);
		}
		return planRepository.existsByMember_MemberIdAndPlanTypeAndStatus(memberId, type, "ACTIVE");
	}




	@Override
	public List<Map<String, Object>> pastPlan(Long memberId, String type) throws Exception {
		List<PlanDto> pastPlanlanList = planRepository.findByMember_MemberIdAndPlanTypeAndStatusNotOrderByStartDateDesc(memberId, type, "ACTIVE")
				.stream()
				.map(plan->plan.toDto())
				.collect(Collectors.toList());
		List<Map<String, Object>> list = new ArrayList<>();
		for(PlanDto p : pastPlanlanList) {
			Map<String, Object> map = new HashMap<>();
			map.put("planId", p.getPlanId());
			map.put("name", p.getName());
			map.put("startDate", p.getStartDate());
			map.put("endDate", p.getEndDate());
			list.add(map);
		} 
		return list;
	}

}
