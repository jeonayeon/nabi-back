package com.nabi.service.plan;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.entity.Plan;
import com.nabi.entity.Study;
import com.nabi.repository.PlanRepository;
import com.nabi.repository.StudyRepository;

@Service
public class PlanEndServiceImpl implements PlanEndService {

	@Autowired
	private PlanRepository planRepository;

	@Autowired
	private StudyRepository studyRepository;

	private static final Map<String, String> SUBJECT_NAME = Map.of("KOREAN", "국어", "ENGLISH", "영어", "MATH", "수학");

	/** 내 플랜이고 종류가 맞고 끝난 플랜만 */
	private Plan endedPlan(Long memberId, String type, Long planId) {
		Plan plan = planRepository.findById(planId).orElseThrow(() -> new IllegalArgumentException("플랜을 찾을 수 없어요"));
		if (!plan.getMember().getMemberId().equals(memberId) || !type.equals(plan.getPlanType())) {
			throw new IllegalArgumentException("플랜을 찾을 수 없어요");
		}
		if ("ACTIVE".equals(plan.getStatus())) {
			throw new IllegalArgumentException("아직 진행 중인 플랜이에요");
		}
		return plan;
	}

	/** 끝낸 날: 끝내기 때 저장한 completed_at. 그 칸이 생기기 전에 끝낸 플랜은 마지막 수정일로 본다 */
	private static LocalDate endedDate(Plan plan) {
		return plan.getCompletedAt() != null ? plan.getCompletedAt().toLocalDate() : plan.getUpdatedAt().toLocalDate();
	}

	/** 마지막으로 진행한 날: 예정 종료일과 끝낸 날 중 앞선 날 (시작일보다 앞이면 진행한 날이 없다) */
	private static LocalDate lastDay(Plan plan) {
		LocalDate ended = endedDate(plan);
		return ended.isBefore(plan.getEndDate()) ? ended : plan.getEndDate();
	}

	/** 과목 플랜 id → 과목 코드 (국영수 순, 없는 과목은 빠진다) */
	private static Map<Long, String> subjectOf(Plan plan) {
		Map<Long, String> m = new LinkedHashMap<>();
		if (plan.getKorSubjectPlan() != null) m.put(plan.getKorSubjectPlan().getSubjectPlanId(), "KOREAN");
		if (plan.getEngSubjectPlan() != null) m.put(plan.getEngSubjectPlan().getSubjectPlanId(), "ENGLISH");
		if (plan.getMathSubjectPlan() != null) m.put(plan.getMathSubjectPlan().getSubjectPlanId(), "MATH");
		return m;
	}

	/** from~to(포함)의 활성 할 일. 기간이 비면 빈 목록 */
	private List<Study> studies(Long planId, LocalDate from, LocalDate to) {
		if (to.isBefore(from)) return new ArrayList<>();
		return studyRepository.findByPlan_PlanIdAndIsActiveTrueAndStudyDateBetweenOrderByStudyDateAscStudyIdAsc(planId, from, to);
	}

	@Transactional(readOnly = true)
	@Override
	public Map<String, Object> summary(Long memberId, String type, Long planId) throws Exception {
		return summaryOf(endedPlan(memberId, type, planId));
	}

	private Map<String, Object> summaryOf(Plan plan) {
		LocalDate start = plan.getStartDate();
		LocalDate end = plan.getEndDate();
		LocalDate endedDate = endedDate(plan);
		LocalDate lastDay = lastDay(plan);
		long dayTotal = ChronoUnit.DAYS.between(start, end) + 1;
		long dayDone = lastDay.isBefore(start) ? 0 : ChronoUnit.DAYS.between(start, lastDay) + 1;

		// 진행한 날까지의 할 일만 센다. 일찍 끝냈을 때 오지 않은 날의 할 일로 비율이 내려가지 않게
		List<Study> list = studies(plan.getPlanId(), start, lastDay);

		long checked = list.stream().filter(Study::getChecked).count();
		long suggestTotal = list.stream().filter(s -> "SUGGEST".equals(s.getCategory())).count();
		long suggestChecked = list.stream().filter(s -> "SUGGEST".equals(s.getCategory()) && s.getChecked()).count();

		List<Map<String, Object>> subjects = new ArrayList<>();
		for (Map.Entry<Long, String> e : subjectOf(plan).entrySet()) {
			long t = list.stream().filter(s -> e.getKey().equals(s.getSubjectPlan().getSubjectPlanId())).count();
			long c = list.stream().filter(s -> e.getKey().equals(s.getSubjectPlan().getSubjectPlanId()) && s.getChecked()).count();
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("code", e.getValue());
			one.put("name", SUBJECT_NAME.get(e.getValue()));
			one.put("checked", c);
			one.put("total", t);
			one.put("rate", rate(c, t));
			subjects.add(one);
		}

		Map<String, Object> out = new LinkedHashMap<>();
		out.put("planId", plan.getPlanId());
		out.put("planType", plan.getPlanType());
		out.put("name", plan.getName());
		out.put("startDate", start.toString());
		out.put("endDate", end.toString());
		out.put("endedDate", endedDate.toString());
		out.put("earlyEnd", endedDate.isBefore(end));
		out.put("dayDone", dayDone);
		out.put("dayTotal", dayTotal);
		out.put("checked", checked);
		out.put("total", list.size());
		out.put("rate", rate(checked, list.size()));
		out.put("suggestChecked", suggestChecked);
		out.put("suggestTotal", suggestTotal);
		out.put("subjects", subjects);
		return out;
	}

	@Transactional(readOnly = true)
	@Override
	public Map<String, Object> past(Long memberId, String type, Long planId) throws Exception {
		Plan plan = endedPlan(memberId, type, planId);
		Map<String, Object> out = summaryOf(plan);

		// 주차: 시작일이 속한 주의 월요일부터 마지막으로 진행한 날이 속한 주까지
		LocalDate start = plan.getStartDate();
		LocalDate lastDay = lastDay(plan);
		List<Study> all = studies(planId, start, lastDay);
		List<Map<String, Object>> weeks = new ArrayList<>();
		if (!lastDay.isBefore(start)) {
			int no = 1;
			for (LocalDate mon = monday(start); !mon.isAfter(lastDay); mon = mon.plusDays(7), no++) {
				LocalDate from = mon, to = mon.plusDays(6);
				long t = all.stream().filter(s -> !s.getStudyDate().isBefore(from) && !s.getStudyDate().isAfter(to)).count();
				long c = all.stream().filter(s -> !s.getStudyDate().isBefore(from) && !s.getStudyDate().isAfter(to) && s.getChecked()).count();
				Map<String, Object> w = new LinkedHashMap<>();
				w.put("weekNo", no);
				w.put("weekStart", from.toString());
				w.put("weekEnd", to.toString());
				w.put("checked", c);
				w.put("total", t);
				w.put("rate", rate(c, t));
				weeks.add(w);
			}
		}
		out.put("weeks", weeks);
		return out;
	}

	@Transactional(readOnly = true)
	@Override
	public Map<String, Object> pastWeek(Long memberId, String type, Long planId, LocalDate weekStart) throws Exception {
		Plan plan = endedPlan(memberId, type, planId);
		LocalDate start = plan.getStartDate();
		LocalDate lastDay = lastDay(plan);
		LocalDate mon = monday(weekStart);
		LocalDate sun = mon.plusDays(6);
		if (lastDay.isBefore(start) || sun.isBefore(start) || mon.isAfter(lastDay)) {
			throw new IllegalArgumentException("플랜 기간 밖의 주예요");
		}

		// 이 주에서 플랜 기간인 날: 시작일과 끝낸 날 사이
		LocalDate firstDay = mon.isBefore(start) ? start : mon;
		LocalDate weekLast = sun.isAfter(lastDay) ? lastDay : sun;
		Map<Long, String> subjectOf = subjectOf(plan);
		List<Map<String, Object>> studyList = new ArrayList<>();
		for (Study s : studies(planId, firstDay, weekLast)) {
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("studyId", s.getStudyId());
			one.put("subject", subjectOf.get(s.getSubjectPlan().getSubjectPlanId()));
			one.put("category", s.getCategory());
			one.put("originType", s.getSourceSuggest() == null
			        ? null : s.getSourceSuggest().getOriginType());   // 레벨테스트 제안이면 "레벨테스트"로 표시한다
			one.put("title", s.getTitle());
			one.put("studyDate", s.getStudyDate().toString());
			one.put("estMinutes", s.getEstMinutes());
			one.put("checked", s.getChecked());
			studyList.add(one);
		}

		Map<String, Object> out = new LinkedHashMap<>();
		out.put("weekNo", ChronoUnit.WEEKS.between(monday(start), mon) + 1);
		out.put("weekStart", mon.toString());
		out.put("weekEnd", sun.toString());
		out.put("firstDay", firstDay.toString());
		out.put("lastDay", weekLast.toString());
		out.put("studyList", studyList);
		return out;
	}

	private static LocalDate monday(LocalDate d) {
		return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
	}

	/** 체크 비율(%). 할 일이 없으면 null */
	private static Integer rate(long checked, long total) {
		return total == 0 ? null : (int) Math.round(checked * 100.0 / total);
	}
}
