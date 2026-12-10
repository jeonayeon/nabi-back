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
import com.nabi.entity.ExamSchedule;
import com.nabi.entity.ExamScheduleSubject;
import com.nabi.entity.Plan;
import com.nabi.entity.Study;
import com.nabi.repository.ExamScheduleRepository;
import com.nabi.repository.ExamScheduleSubjectRepository;
import com.nabi.repository.PlanQueryRepository;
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
	
	@Autowired
	private PlanQueryRepository planQueryRepository;
	
	@Autowired
	private ExamScheduleRepository examScheduleRepository;
	
	@Autowired
	private ExamScheduleSubjectRepository examScheduleSubjectRepository;
	
	
	

	@Transactional(readOnly = true)
	@Override
	public Map<String, Object> week(Long memberId, String type, LocalDate date) throws Exception {
		if (!type.equals("NAESIN") && !type.equals("JEONGSI")) {
			throw new IllegalArgumentException("플랜 타입이 올바르지 않습니다: " + type);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		PlanDto activePlan = planRepository.selectActivePlan(memberId, type)
				.orElseThrow(() -> new Exception(("JEONGSI".equals(type) ? "정시" : "내신") + "플랜 조회 오류"))
				.toDto();
		result.put("planName", activePlan.getName());
		result.put("planStartDate", activePlan.getStartDate());
		result.put("planEndDate", activePlan.getEndDate());
		result.put("planId", activePlan.getPlanId());

		result.put("isWeekCheck",
				planWeekCheckRepository.existsByPlan_PlanIdAndStatus(activePlan.getPlanId(), "PENDING"));

		// 지난 플랜: 제목과 기간만
		List<Map<String, Object>> pastPlanList = new ArrayList<>();
		for (Plan p : planRepository.findByMember_MemberIdAndPlanTypeAndStatusNotOrderByStartDateDesc(memberId, type, "ACTIVE")) {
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
		if (activePlan.getKorSubjectPlanId() != null) subjectOf.put(activePlan.getKorSubjectPlanId(), "KOR");
		if (activePlan.getEngSubjectPlanId() != null) subjectOf.put(activePlan.getEngSubjectPlanId(), "ENG");
		if (activePlan.getMathSubjectPlanId() != null) subjectOf.put(activePlan.getMathSubjectPlanId(), "MATH");

		// 이번주 할 일: 월~일, 플랜 id로 조회
		LocalDate monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		LocalDate sunday = date.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
		List<Map<String, Object>> studyList = new ArrayList<>();
		for (Study s : studyRepository.findByPlan_PlanIdAndIsActiveTrueAndStudyDateBetweenOrderByStudyDateAscStudyIdAsc(
				activePlan.getPlanId(), monday, sunday)) {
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

		// 시험: 플랜의 목표 시험(end_exam) 중 이번 주에 시험일이 있는 것만. 그날 무슨 시험인지만 준다
		List<Map<String, Object>> exams = new ArrayList<>();
		ExamSchedule endExam = activePlan.getEndExamId() == null ? null
				: examScheduleRepository.findById(activePlan.getEndExamId()).orElse(null);
		if (endExam != null) {
			List<ExamScheduleSubject> subjectExams = examScheduleSubjectRepository
					.findBySchedule_ScheduleIdAndExamDateBetweenOrderByExamDateAsc(endExam.getScheduleId(), monday, sunday);
			if (!subjectExams.isEmpty()) {
				// 과목별 시험일이 있으면 과목마다 한 건
				for (ExamScheduleSubject es : subjectExams) {
					Map<String, Object> one = new LinkedHashMap<>();
					one.put("examDate", es.getExamDate());
					one.put("subject", es.getSubjectCode() == null ? null : es.getSubjectCode().getSubjectCode());
					one.put("examName", endExam.getExamName());
					exams.add(one);
				}
			} else if (endExam.getStartDate() != null
					&& examScheduleSubjectRepository.findBySchedule_ScheduleIdOrderByExamDateAsc(endExam.getScheduleId()).isEmpty()) {
				// 과목 행이 없는 시험(정시 등): 시험 기간의 날마다 한 건 (과목 없음)
				LocalDate examEnd = endExam.getEndDate() == null ? endExam.getStartDate() : endExam.getEndDate();
				for (LocalDate d = endExam.getStartDate(); !d.isAfter(examEnd); d = d.plusDays(1)) {
					if (d.isBefore(monday) || d.isAfter(sunday)) continue;
					Map<String, Object> one = new LinkedHashMap<>();
					one.put("examDate", d);
					one.put("subject", null);
					one.put("examName", endExam.getExamName());
					exams.add(one);
				}
			}
		}
		result.put("exams", exams);
		// D-day 기준일: 1단계에서 고른 시험이 끝나는 날. 시험 없이 직접 정한 플랜은 null (화면이 planEndDate로 센다)
		result.put("endExamDate", endExam == null ? null : (endExam.getEndDate() == null ? endExam.getStartDate() : endExam.getEndDate()));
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

	@Transactional
	@Override
	public Long planEnd(Long memberId, Long planId, String type) throws Exception {
		return planQueryRepository.endPlan(memberId, planId, type);		
	}



	@Transactional
	@Override
	public Long check(Long memberId, Long studyId, boolean checked, String type) throws Exception {
		if (!"NAESIN".equals(type) && !"JEONGSI".equals(type)) {
			throw new IllegalArgumentException("플랜 종류가 올바르지 않습니다: " + type);
		}
		long changed = planQueryRepository.setStudyChecked(memberId, studyId, checked, type);
		if (changed == 0) {
			// 없는 할 일, 다른 사람의 할 일, 끝난 플랜, 다른 종류 플랜, 지워진 할 일
			throw new IllegalArgumentException("바꿀 수 있는 할 일이 아닙니다: " + studyId);
		}
		return changed;
	}

	@Transactional(readOnly = true)
	@Override
	public Map<String, Object> todoDetail(Long memberId, Long studyId, String type) throws Exception {
		if (!"NAESIN".equals(type) && !"JEONGSI".equals(type)) {
			throw new IllegalArgumentException("플랜 종류가 올바르지 않습니다: " + type);
		}
		// 이 할 일 (없거나 볼 수 없는 할 일이면 리포지토리가 예외)
		Map<String, Object> result = planQueryRepository.getTodoDetail(memberId, studyId, type);

		// 과목 플랜 id → 과목 코드
		Long planId = (Long) result.get("planId");
		PlanDto planDto = planRepository.findById(planId)
				.orElseThrow(() -> new IllegalArgumentException("플랜이 없습니다: " + planId))
				.toDto();
		Map<Long, String> subjectOf = new HashMap<>();
		if (planDto.getKorSubjectPlanId() != null) subjectOf.put(planDto.getKorSubjectPlanId(), "KOR");
		if (planDto.getEngSubjectPlanId() != null) subjectOf.put(planDto.getEngSubjectPlanId(), "ENG");
		if (planDto.getMathSubjectPlanId() != null) subjectOf.put(planDto.getMathSubjectPlanId(), "MATH");

		// 같은 날 할 일: 이 할 일의 날짜 기준 (오늘 기준이 아님)
		LocalDate studyDate = (LocalDate) result.get("studyDate");
		List<Map<String, Object>> dayStudyList = new ArrayList<>();
		for (Study s : studyRepository.findByPlan_PlanIdAndIsActiveTrueAndStudyDateBetweenOrderByStudyDateAscStudyIdAsc(
				planId, studyDate, studyDate)) {
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("studyId", s.getStudyId());
			one.put("subject", subjectOf.get(s.getSubjectPlan().getSubjectPlanId()));
			one.put("title", s.getTitle());
			one.put("estMinutes", s.getEstMinutes());
			one.put("checked", s.getChecked());
			dayStudyList.add(one);
		}
		result.put("dayStudyList", dayStudyList);
		return result;
	}

}
