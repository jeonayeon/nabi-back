package com.nabi.service.plan;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.entity.Plan;
import com.nabi.entity.PlanSuggestion;
import com.nabi.entity.Study;
import com.nabi.entity.SubjectPlan;
import com.nabi.repository.PlanRepository;
import com.nabi.repository.PlanSuggestionRepository;
import com.nabi.repository.StudyRepository;

@Service
public class PlanEditServiceImpl implements PlanEditService {

	// 할 일 추가(PlanServiceImpl)와 같은 값
	private static final int MIN_MINUTES = 5;
	private static final int MAX_MINUTES = 600;
	private static final int MEMO_MAX = 1000;

	@Autowired
	private PlanRepository planRepository;

	@Autowired
	private PlanSuggestionRepository planSuggestionRepository;

	@Autowired
	private StudyRepository studyRepository;

	@Autowired
	private PlanService planService;

	@Autowired
	private PlanStudyService planStudyService;

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> suggestions(Long memberId, String type) throws Exception {
		Plan plan = activePlan(memberId, type);
		Map<Long, String> subjectOf = subjectOf(plan);

		List<Map<String, Object>> list = new ArrayList<>();
		for (PlanSuggestion ps : planSuggestionRepository
				.findBySubjectPlan_SubjectPlanIdInOrderBySuggestIdAsc(subjectOf.keySet())) {
			if (!canAdd(ps)) continue;
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("suggestId", ps.getSuggestId());
			one.put("subject", subjectOf.get(ps.getSubjectPlan().getSubjectPlanId()));
			one.put("title", ps.getTitle());
			one.put("reason", ps.getReason());
			one.put("estMinutes", ps.getEstMinutes());
			list.add(one);
		}

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("planId", plan.getPlanId());
		result.put("suggestions", list);
		return result;
	}

	// 다시 쓰는 메서드들이 일반 Exception을 던져서 rollbackFor가 있어야 모두 취소된다
	@Override
	@Transactional(rollbackFor = Exception.class)
	public Map<String, Object> save(Long memberId, String type, Map<String, Object> body) throws Exception {
		Plan plan = activePlan(memberId, type);
		if (!String.valueOf(plan.getPlanId()).equals(String.valueOf(body.get("planId")))) {
			throw new IllegalArgumentException("고치던 플랜이 지금 진행 중인 플랜이 아닙니다");
		}

		List<?> removes = listOf(body, "removes");
		List<?> moves = listOf(body, "moves");
		List<?> adds = listOf(body, "adds");
		List<?> suggests = listOf(body, "suggests");
		if (removes.isEmpty() && moves.isEmpty() && adds.isEmpty() && suggests.isEmpty()) {
			throw new IllegalArgumentException("바뀐 내용이 없습니다");
		}

		// 1) 빼기
		for (Object o : removes) {
			Long studyId = toLong(o);
			checkInPlan(plan, studyId);
			planStudyService.deleteStudy(memberId, studyId);
		}
		// 2) 날짜 옮기기
		for (Object o : moves) {
			Map<?, ?> m = (Map<?, ?>) o;
			Long studyId = toLong(m.get("studyId"));
			checkInPlan(plan, studyId);
			planStudyService.changeStudyDay(memberId, studyId, LocalDate.parse(String.valueOf(m.get("day"))));
		}
		// 3) 직접 추가
		for (Object o : adds) {
			Map<String, Object> one = new LinkedHashMap<>();
			((Map<?, ?>) o).forEach((k, v) -> one.put(String.valueOf(k), v));
			planService.addStudy(memberId, one, type);
		}
		// 4) 제안 넣기
		Set<Long> myPlans = subjectOf(plan).keySet();
		for (Object o : suggests) addSuggest(plan, myPlans, (Map<?, ?>) o);

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("removed", removes.size());
		result.put("moved", moves.size());
		result.put("added", adds.size());
		result.put("suggested", suggests.size());
		return result;
	}

	/** 제안을 할 일로 넣는다. 전에 뺀 할 일이 있으면 그걸 되살려서, 만들어 둔 예제 문제를 다시 쓴다 */
	private void addSuggest(Plan plan, Set<Long> myPlans, Map<?, ?> m) {
		Long suggestId = toLong(m.get("suggestId"));
		PlanSuggestion ps = planSuggestionRepository.findById(suggestId)
				.orElseThrow(() -> new IllegalArgumentException("없는 제안입니다: " + suggestId));
		if (!myPlans.contains(ps.getSubjectPlan().getSubjectPlanId())) {
			throw new IllegalArgumentException("이 플랜의 제안이 아닙니다: " + suggestId);
		}
		if (!canAdd(ps)) throw new IllegalArgumentException("이미 플랜에 있는 제안입니다: " + suggestId);

		LocalDate day = LocalDate.parse(String.valueOf(m.get("studyDate")));
		if (day.isBefore(LocalDate.now()) || day.isBefore(plan.getStartDate()) || day.isAfter(plan.getEndDate())) {
			throw new IllegalArgumentException("플랜 기간 안의 오늘 이후 날짜만 고를 수 있습니다: " + day);
		}
		int minutes = Integer.parseInt(String.valueOf(m.get("estMinutes")));
		if (minutes < MIN_MINUTES || minutes > MAX_MINUTES) {
			throw new IllegalArgumentException("예상 시간은 " + MIN_MINUTES + "분부터 " + MAX_MINUTES + "분까지입니다");
		}
		String memo = m.get("memo") == null ? null : String.valueOf(m.get("memo")).trim();
		if (memo != null && memo.isEmpty()) memo = null;
		if (memo != null && memo.length() > MEMO_MAX) {
			throw new IllegalArgumentException("메모는 " + MEMO_MAX + "자까지 쓸 수 있습니다");
		}

		Study old = studyRepository
				.findFirstBySourceSuggest_SuggestIdAndIsActiveFalseOrderByStudyIdDesc(suggestId).orElse(null);
		if (old != null) {
			old.setIsActive(true);
			old.setChecked(false);
			old.setCheckedAt(null);
			old.setTitle(ps.getTitle());           // 며칠로 나뉘었던 제안이면 제목에 (3/3)이 남아 있을 수 있다
			old.setStudyDate(day);
			old.setEstMinutes(minutes);
			if (memo != null) old.setMemo(memo);   // 안 적었으면 전에 쓴 메모를 그대로 둔다
		} else {
			studyRepository.save(Study.builder()
					.studyGroupId(ps.getSuggestId())   // 플랜 만들기와 같이 제안 id로 묶는다
					.plan(plan)
					.subjectPlan(ps.getSubjectPlan())
					.category("SUGGEST")
					.title(ps.getTitle())
					.studyDate(day)
					.estMinutes(minutes)
					.memo(memo)
					.sourceSuggest(ps)
					.reason(ps.getReason())
					.reasonTags("[\"직접 넣은 제안\"]")
					.steps(ps.getSteps())
					.build());
		}
		ps.setStatus("ADDED");
		ps.setStartDate(day);
		ps.setEndDate(day);
		ps.setEstMinutes(minutes);
	}

	/** 넣을 수 있는 제안: OFFERED이거나, ADDED인데 플랜에 남은 할 일이 없는 것 (예전에 빼면서 상태를 안 되돌린 제안) */
	private boolean canAdd(PlanSuggestion ps) {
		return "OFFERED".equals(ps.getStatus())
				|| !studyRepository.existsBySourceSuggest_SuggestIdAndIsActiveTrue(ps.getSuggestId());
	}

	/** 이 플랜의 할 일인지. 본인 확인과 나머지 조건은 할 일 메서드가 검사한다 */
	private void checkInPlan(Plan plan, Long studyId) {
		Study study = studyRepository.findById(studyId)
				.orElseThrow(() -> new IllegalArgumentException("없는 할 일입니다: " + studyId));
		if (!study.getPlan().getPlanId().equals(plan.getPlanId())) {
			throw new IllegalArgumentException("이 플랜의 할 일이 아닙니다: " + studyId);
		}
	}

	private Plan activePlan(Long memberId, String type) {
		return planRepository.selectActivePlan(memberId, type)
				.orElseThrow(() -> new IllegalArgumentException("진행 중인 플랜이 없습니다"));
	}

	/** 과목 플랜 id → 과목 코드 */
	private static Map<Long, String> subjectOf(Plan plan) {
		Map<Long, String> map = new LinkedHashMap<>();
		put(map, plan.getKorSubjectPlan(), "KOR");
		put(map, plan.getEngSubjectPlan(), "ENG");
		put(map, plan.getMathSubjectPlan(), "MATH");
		return map;
	}

	private static void put(Map<Long, String> map, SubjectPlan sp, String code) {
		if (sp != null) map.put(sp.getSubjectPlanId(), code);
	}

	private static List<?> listOf(Map<String, Object> body, String key) {
		Object v = body.get(key);
		return v instanceof List ? (List<?>) v : List.of();
	}

	private static Long toLong(Object o) {
		return Long.valueOf(String.valueOf(o));
	}
}
