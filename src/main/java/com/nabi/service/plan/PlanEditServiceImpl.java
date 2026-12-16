package com.nabi.service.plan;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

import org.hibernate.Session;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.ExamSchedule;
import com.nabi.entity.ExamScheduleSubject;
import com.nabi.entity.Plan;
import com.nabi.entity.PlanSuggestion;
import com.nabi.entity.Study;
import com.nabi.entity.SubjectLearningItem;
import com.nabi.entity.SubjectPlan;
import com.nabi.repository.ExamScheduleSubjectRepository;
import com.nabi.repository.PlanRepository;
import com.nabi.repository.PlanSuggestionRepository;
import com.nabi.repository.StudyRepository;
import com.nabi.repository.SubjectLearningItemRepository;

@Service
public class PlanEditServiceImpl implements PlanEditService {

	// 할 일 추가(PlanServiceImpl)와 같은 값
	private static final int MIN_MINUTES = 5;
	private static final int MAX_MINUTES = 600;
	private static final int MEMO_MAX = 1000;

	// 플랜 구조
	private static final ObjectMapper OM = new ObjectMapper();
	private static final String[] WEEKDAY_KO = { "월", "화", "수", "목", "금", "토", "일" };
	private static final int DAY_MAX_MINUTES = 720;    // 만들기 3단계와 같게 하루 12시간까지
	private static final int RATIO_MIN = 5;            // 과목 비율은 5%부터
	private static final int OFF_MAX_DAYS = 14;        // 날짜로 빼기는 한 번에 14일까지
	private static final int OFF_MAX_RANGES = 50;
	private static final int SAVE_BATCH = 100;         // 확정할 때 할 일 수백 개를 이만큼씩 묶어서 저장한다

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

	@Autowired
	private SubjectLearningItemRepository subjectLearningItemRepository;

	@Autowired
	private ExamScheduleSubjectRepository examScheduleSubjectRepository;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@PersistenceContext
	private EntityManager em;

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
			one.put("originType", ps.getOriginType());   // 레벨테스트 제안이면 화면에서 "레벨테스트"로 표시한다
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
		return applyTodo(memberId, type, activePlan(memberId, type), body);
	}

	private Map<String, Object> applyTodo(Long memberId, String type, Plan plan, Map<String, Object> body) throws Exception {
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

	// ───────────────────────── 플랜 구조 (시간 · 쉬는 날 · 비율) ─────────────────────────

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> structure(Long memberId, String type) throws Exception {
		Plan plan = activePlan(memberId, type);
		Setting now = settingOf(plan);

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("planId", plan.getPlanId());
		result.put("dayMinutes", now.dayMinutes);
		result.put("offWeekdays", now.offWeekdays);
		result.put("offRanges", now.offRanges);
		result.put("ratio", now.ratio);
		// AI가 처음 제안한 비율. 지금 과목과 맞지 않거나 합이 100이 아니면 되돌릴 수 없어서 보내지 않는다
		Map<String, Integer> ai = parse(plan.getAiRatioPct(), new TypeReference<Map<String, Integer>>() {}, Map.of());
		boolean aiOk = ai.keySet().equals(now.ratio.keySet())
				&& ai.values().stream().allMatch(v -> v != null && v >= RATIO_MIN)
				&& ai.values().stream().mapToInt(Integer::intValue).sum() == 100;
		result.put("aiRatio", aiOk ? ai : null);

		List<Map<String, Object>> exams = new ArrayList<>();
		ExamSchedule endExam = plan.getEndExam();
		if (endExam != null) {
			Map<String, LocalDate> dates = examDates(plan);
			for (String code : now.ratio.keySet()) {
				Map<String, Object> one = new LinkedHashMap<>();
				one.put("subject", code);
				one.put("examName", endExam.getExamName());
				one.put("examDate", dates.getOrDefault(code, dates.isEmpty() ? endExam.getStartDate() : null));
				exams.add(one);
			}
		}
		result.put("exams", exams);
		return result;
	}

	@Override
	public Map<String, Object> previewStructure(Long memberId, String type, Map<String, Object> body) throws Exception {
		return runStructure(memberId, type, body, true);
	}

	@Override
	public Map<String, Object> saveStructure(Long memberId, String type, Map<String, Object> body) throws Exception {
		return runStructure(memberId, type, body, false);
	}

	/** 미리보기도 확정과 똑같이 실행하고 마지막에 되돌린다. 그래서 보여 준 숫자와 실제로 바뀌는 내용이 같다 */
	private Map<String, Object> runStructure(Long memberId, String type, Map<String, Object> body, boolean preview) {
		return new TransactionTemplate(transactionManager).execute(status -> {
			try {
				em.unwrap(Session.class).setJdbcBatchSize(SAVE_BATCH);
				Map<String, Object> result = applyStructure(memberId, type, body);
				if (preview) status.setRollbackOnly();
				return result;
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {                        // 일반 Exception도 모두 취소되게
				throw new IllegalStateException(e.getMessage(), e);
			}
		});
	}

	private Map<String, Object> applyStructure(Long memberId, String type, Map<String, Object> body) throws Exception {
		Plan plan = activePlan(memberId, type);
		if (!String.valueOf(plan.getPlanId()).equals(String.valueOf(body.get("planId")))) {
			throw new IllegalArgumentException("고치던 플랜이 지금 진행 중인 플랜이 아닙니다");
		}
		Setting old = settingOf(plan);
		Setting now = readSetting(body.get("structure"), old);
		Map<?, ?> todo = body.get("todo") instanceof Map ? (Map<?, ?>) body.get("todo") : Map.of();
		boolean hasTodo = List.of("removes", "moves", "adds", "suggests").stream()
				.anyMatch(k -> todo.get(k) instanceof List && !((List<?>) todo.get(k)).isEmpty());
		if (!hasTodo && now.same(old)) throw new IllegalArgumentException("바뀐 내용이 없습니다");

		LocalDate today = LocalDate.now();
		LocalDate from = today;
		if ("NEXT_MONDAY".equals(body.get("from"))) from = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		else if (!"TODAY".equals(body.get("from"))) throw new IllegalArgumentException("적용할 날을 골라 주세요");
		if (plan.getStartDate().isAfter(from)) from = plan.getStartDate();
		if (from.isAfter(plan.getEndDate())) throw new IllegalArgumentException("플랜이 끝난 뒤라 그때부터 적용할 수 없습니다");

		Map<Long, LocalDate> dateBefore = new HashMap<>();
		Map<Long, Integer> minutesBefore = new HashMap<>();
		for (Study s : studies(plan, plan.getStartDate())) {
			dateBefore.put(s.getStudyId(), s.getStudyDate());
			minutesBefore.put(s.getStudyId(), s.getEstMinutes());
		}

		// 1) 할 일 · 학습 제안 탭에서 고친 것
		Set<Long> pinned = new HashSet<>();                // 학생이 방금 날짜를 정한 할 일은 움직이지 않는다
		int removed = 0, added = 0;
		if (hasTodo) {
			Map<String, Object> one = new LinkedHashMap<>();
			todo.forEach((k, v) -> one.put(String.valueOf(k), v));
			one.put("planId", plan.getPlanId());
			Map<String, Object> done = applyTodo(memberId, type, plan, one);
			removed = (Integer) done.get("removed");
			added = (Integer) done.get("added") + (Integer) done.get("suggested");
			for (Object o : listOf(one, "moves")) pinned.add(toLong(((Map<?, ?>) o).get("studyId")));
		}

		// 여기서 한 번만 읽고 끝까지 이 목록을 쓴다. 뒤에서 다시 조회하면 미리보기에서도 바뀐 할 일을 모두 DB에 쓰게 되어 느리다
		List<Study> all = studies(plan, plan.getStartDate());

		// 2) 플랜 구조 저장
		plan.setMonMinutes(now.dayMinutes.get("월"));
		plan.setTueMinutes(now.dayMinutes.get("화"));
		plan.setWedMinutes(now.dayMinutes.get("수"));
		plan.setThuMinutes(now.dayMinutes.get("목"));
		plan.setFriMinutes(now.dayMinutes.get("금"));
		plan.setSatMinutes(now.dayMinutes.get("토"));
		plan.setSunMinutes(now.dayMinutes.get("일"));
		Map<String, Object> excluded = new LinkedHashMap<>();
		excluded.put("weekdays", now.offWeekdays);
		excluded.put("ranges", now.offRanges);
		plan.setExcludedDates(OM.writeValueAsString(excluded));
		plan.setRatioPct(OM.writeValueAsString(now.ratio));

		// 3) 남은 할 일의 시간과 날짜 다시 맞추기
		Map<Long, String> subjectOf = subjectOf(plan);
		Map<LocalDate, StructurePlanner.Day> days = new LinkedHashMap<>();
		for (LocalDate d = from; !d.isAfter(plan.getEndDate()); d = d.plusDays(1)) {
			days.put(d, new StructurePlanner.Day(d, old.minutesOn(d), now.minutesOn(d)));
		}
		List<Study> active = new ArrayList<>();
		for (Study s : all) if (!s.getStudyDate().isBefore(from)) active.add(s);
		Map<Long, SubjectLearningItem> items = new HashMap<>();
		Set<Long> itemIds = new HashSet<>();
		for (Study s : active) if ("LECTURE".equals(s.getCategory())) itemIds.add(s.getStudyGroupId());
		for (SubjectLearningItem it : subjectLearningItemRepository.findAllById(itemIds)) items.put(it.getItemId(), it);

		List<StructurePlanner.Task> tasks = new ArrayList<>();
		Map<Long, Study> studyById = new HashMap<>();
		Map<String, LocalDate> lastDay = new HashMap<>();
		for (Study s : active) {
			Long id = s.getStudyId();
			String code = subjectOf.get(s.getSubjectPlan().getSubjectPlanId());
			boolean suggest = "SUGGEST".equals(s.getCategory());
			boolean user = s.getCategory() != null && s.getCategory().startsWith("USER_");
			if ("NAESIN".equals(type) && !user) lastDay.merge(code, s.getStudyDate(), (a, b) -> a.isAfter(b) ? a : b);
			// 체크한 것, 직접 넣은 것, 방금 옮기거나 넣은 것은 그대로 둔다
			if (Boolean.TRUE.equals(s.getChecked()) || user || pinned.contains(id) || !dateBefore.containsKey(id)) {
				days.get(s.getStudyDate()).fixed += s.getEstMinutes();
				continue;
			}
			SubjectLearningItem item = "LECTURE".equals(s.getCategory()) ? items.get(s.getStudyGroupId()) : null;
			boolean lecture = item != null
					&& !parse(item.getLectureDays(), new TypeReference<List<Object>>() {}, List.of()).isEmpty();
			// 제안 id와 학습 항목 id는 서로 겹칠 수 있어 앞에 종류를 붙인다
			tasks.add(new StructurePlanner.Task(id, (suggest ? "s" : "i") + s.getStudyGroupId(), code, lecture, !suggest,
					s.getStudyDate(), s.getEstMinutes()));
			studyById.put(id, s);
		}
		if ("NAESIN".equals(type)) {
			// 과목마다 시험 전날까지만 공부하고, 시험 전날에는 그 시험 과목만 넣는다 (플랜 만들기와 같은 규칙)
			for (Map.Entry<String, LocalDate> e : examDates(plan).entrySet()) {
				LocalDate eve = e.getValue().minusDays(1);
				lastDay.put(e.getKey(), eve);
				StructurePlanner.Day d = days.get(eve);
				if (d == null) continue;
				if (d.only == null) d.only = new HashSet<>();
				d.only.add(e.getKey());
			}
		}
		Map<String, int[]> ratio = new HashMap<>();
		for (String code : now.ratio.keySet()) ratio.put(code, new int[] { old.ratio.get(code), now.ratio.get(code) });
		if (!now.same(old)) {                              // 할 일만 고쳤으면 다른 할 일은 건드리지 않는다
			StructurePlanner.plan(new ArrayList<>(days.values()), tasks, ratio, lastDay);
			for (StructurePlanner.Task t : tasks) {
				Study s = studyById.get(t.id);
				s.setStudyDate(t.date);
				s.setEstMinutes(t.minutes);
			}
		}

		// 4) 바뀐 내용 세기
		int resized = 0;
		Set<LocalDate> touched = new HashSet<>();
		Map<LocalDate, Integer> load = new LinkedHashMap<>();
		for (LocalDate d : days.keySet()) load.put(d, 0);
		List<Map<String, Object>> moves = new ArrayList<>();
		Set<Long> left = new HashSet<>();
		for (Study s : all) {
			Long id = s.getStudyId();
			left.add(id);
			if (load.containsKey(s.getStudyDate())) load.merge(s.getStudyDate(), s.getEstMinutes(), Integer::sum);
			LocalDate was = dateBefore.get(id);
			if (was == null) {
				touched.add(s.getStudyDate());
				continue;
			}
			if (!minutesBefore.get(id).equals(s.getEstMinutes())) {
				resized++;
				touched.add(s.getStudyDate());
			}
			if (!was.equals(s.getStudyDate())) {
				touched.add(was);
				touched.add(s.getStudyDate());
				Map<String, Object> m = new LinkedHashMap<>();
				m.put("subject", subjectOf.get(s.getSubjectPlan().getSubjectPlanId()));
				m.put("title", s.getTitle());
				m.put("from", was);
				m.put("to", s.getStudyDate());
				moves.add(m);
			}
		}
		for (Map.Entry<Long, LocalDate> e : dateBefore.entrySet()) if (!left.contains(e.getKey())) touched.add(e.getValue());
		List<Map<String, Object>> over = new ArrayList<>();
		for (Map.Entry<LocalDate, Integer> e : load.entrySet()) {
			int can = now.minutesOn(e.getKey());
			if (e.getValue() <= can) continue;
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("date", e.getKey());
			m.put("minutes", e.getValue() - can);
			m.put("off", can == 0);
			over.add(m);
		}

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("from", from);
		result.put("days", touched.size());
		result.put("added", added);
		result.put("removed", removed);
		result.put("moved", moves.size());
		result.put("resized", resized);
		result.put("moves", moves);
		result.put("over", over);                          // 공부 시간을 넘긴 날
		return result;
	}

	/** 이 날부터 플랜 끝까지의 할 일 (뺀 할 일은 빠진다) */
	private List<Study> studies(Plan plan, LocalDate from) {
		return studyRepository.findByPlan_PlanIdAndIsActiveTrueAndStudyDateBetweenOrderByStudyDateAscStudyIdAsc(
				plan.getPlanId(), from, plan.getEndDate());
	}

	/** 과목 → 시험일. 과목별 시험일이 없으면 빈 Map */
	private Map<String, LocalDate> examDates(Plan plan) {
		Map<String, LocalDate> map = new HashMap<>();
		if (plan.getEndExam() == null) return map;
		Set<String> mine = new HashSet<>(subjectOf(plan).values());
		for (ExamScheduleSubject es : examScheduleSubjectRepository
				.findBySchedule_ScheduleIdOrderByExamDateAsc(plan.getEndExam().getScheduleId())) {
			if (es.getSubjectCode() == null || es.getExamDate() == null) continue;
			String code = es.getSubjectCode().getSubjectCode();
			if (mine.contains(code)) map.putIfAbsent(code, es.getExamDate());
		}
		return map;
	}

	/** 요일별 시간 · 쉬는 날 · 비율 한 벌 */
	private static final class Setting {
		final Map<String, Integer> dayMinutes = new LinkedHashMap<>();
		final List<String> offWeekdays = new ArrayList<>();
		final List<Map<String, String>> offRanges = new ArrayList<>();
		final Map<String, Integer> ratio = new LinkedHashMap<>();

		int minutesOn(LocalDate d) {
			String wd = WEEKDAY_KO[d.getDayOfWeek().getValue() - 1];
			if (offWeekdays.contains(wd)) return 0;
			for (Map<String, String> r : offRanges) {
				if (!d.isBefore(LocalDate.parse(r.get("start"))) && !d.isAfter(LocalDate.parse(r.get("end")))) return 0;
			}
			return dayMinutes.get(wd);
		}

		boolean same(Setting o) {
			return dayMinutes.equals(o.dayMinutes) && new HashSet<>(offWeekdays).equals(new HashSet<>(o.offWeekdays))
					&& new HashSet<>(offRanges).equals(new HashSet<>(o.offRanges)) && ratio.equals(o.ratio);
		}
	}

	private static Setting settingOf(Plan p) {
		Setting s = new Setting();
		Integer[] minutes = { p.getMonMinutes(), p.getTueMinutes(), p.getWedMinutes(), p.getThuMinutes(),
				p.getFriMinutes(), p.getSatMinutes(), p.getSunMinutes() };
		for (int i = 0; i < 7; i++) s.dayMinutes.put(WEEKDAY_KO[i], minutes[i] == null ? 0 : minutes[i]);
		Map<String, Object> ex = parse(p.getExcludedDates(), new TypeReference<Map<String, Object>>() {}, Map.of());
		if (ex.get("weekdays") instanceof List) {
			for (Object o : (List<?>) ex.get("weekdays")) s.offWeekdays.add(String.valueOf(o));
		}
		if (ex.get("ranges") instanceof List) {
			for (Object o : (List<?>) ex.get("ranges")) {
				if (!(o instanceof Map)) continue;
				Object a = ((Map<?, ?>) o).get("start"), b = ((Map<?, ?>) o).get("end");
				if (a != null && b != null) s.offRanges.add(range(String.valueOf(a), String.valueOf(b)));
			}
		}
		Map<String, Integer> raw = parse(p.getRatioPct(), new TypeReference<Map<String, Integer>>() {}, Map.of());
		for (String code : subjectOf(p).values()) s.ratio.put(code, raw.getOrDefault(code, 0));
		return s;
	}

	/** 화면에서 온 값을 검사해서 읽는다 */
	private static Setting readSetting(Object raw, Setting old) {
		if (raw == null) return old;                       // 구조 탭은 안 고쳤을 때
		if (!(raw instanceof Map)) throw new IllegalArgumentException("플랜 구조 값이 올바르지 않습니다");
		Map<?, ?> m = (Map<?, ?>) raw;
		Setting s = new Setting();

		Map<?, ?> dm = m.get("dayMinutes") instanceof Map ? (Map<?, ?>) m.get("dayMinutes") : Map.of();
		for (String wd : WEEKDAY_KO) {
			int v = toInt(dm.get(wd));
			if (v < 0 || v > DAY_MAX_MINUTES) throw new IllegalArgumentException("하루 공부 시간은 12시간까지입니다");
			s.dayMinutes.put(wd, v);
		}
		if (m.get("offWeekdays") instanceof List) {
			for (Object o : (List<?>) m.get("offWeekdays")) {
				String wd = String.valueOf(o);
				if (!s.dayMinutes.containsKey(wd)) throw new IllegalArgumentException("요일이 올바르지 않습니다: " + wd);
				if (!s.offWeekdays.contains(wd)) s.offWeekdays.add(wd);
			}
		}
		if (s.dayMinutes.entrySet().stream().noneMatch(e -> e.getValue() > 0 && !s.offWeekdays.contains(e.getKey()))) {
			throw new IllegalArgumentException("하루 이상 공부 시간을 정해 주세요");
		}
		if (m.get("offRanges") instanceof List) {
			for (Object o : (List<?>) m.get("offRanges")) {
				LocalDate a = LocalDate.parse(String.valueOf(((Map<?, ?>) o).get("start")));
				LocalDate b = LocalDate.parse(String.valueOf(((Map<?, ?>) o).get("end")));
				if (b.isBefore(a) || a.plusDays(OFF_MAX_DAYS - 1).isBefore(b)) {
					throw new IllegalArgumentException("날짜는 한 번에 " + OFF_MAX_DAYS + "일까지 뺄 수 있습니다");
				}
				s.offRanges.add(range(a.toString(), b.toString()));
			}
		}
		if (s.offRanges.size() > OFF_MAX_RANGES) throw new IllegalArgumentException("뺀 날짜가 너무 많습니다");

		Map<?, ?> ratio = m.get("ratio") instanceof Map ? (Map<?, ?>) m.get("ratio") : Map.of();
		int sum = 0;
		boolean changed = false;
		for (String code : old.ratio.keySet()) {
			int v = toInt(ratio.get(code));
			s.ratio.put(code, v);
			sum += v;
			if (v != old.ratio.get(code)) changed = true;
		}
		if (changed) {                                     // 안 바꿨으면 예전 값이 어떻든 그대로 둔다
			if (sum != 100) throw new IllegalArgumentException("과목 비율의 합이 100%가 되어야 합니다");
			for (String code : s.ratio.keySet()) {
				if (s.ratio.get(code) < RATIO_MIN && !s.ratio.get(code).equals(old.ratio.get(code))) {
					throw new IllegalArgumentException("과목 비율은 " + RATIO_MIN + "%부터 정할 수 있습니다");
				}
			}
		}
		return s;
	}

	private static Map<String, String> range(String start, String end) {
		Map<String, String> r = new LinkedHashMap<>();
		r.put("start", start);
		r.put("end", end);
		return r;
	}

	private static <T> T parse(String s, TypeReference<T> type, T empty) {
		if (s == null || s.isBlank()) return empty;
		try {
			T v = OM.readValue(s, type);
			return v == null ? empty : v;
		} catch (Exception e) {
			return empty;
		}
	}

	private static int toInt(Object o) {
		return o instanceof Number ? ((Number) o).intValue() : 0;
	}

	private static List<?> listOf(Map<String, Object> body, String key) {
		Object v = body.get(key);
		return v instanceof List ? (List<?>) v : List.of();
	}

	private static Long toLong(Object o) {
		return Long.valueOf(String.valueOf(o));
	}
}
