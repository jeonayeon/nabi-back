package com.nabi.service.plan;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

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
import com.nabi.entity.MemberStudyPace;
import com.nabi.entity.Plan;
import com.nabi.entity.PlanSuggestion;
import com.nabi.entity.Study;
import com.nabi.entity.SubjectLearningItem;
import com.nabi.entity.SubjectPlan;
import com.nabi.repository.ExamScheduleSubjectRepository;
import com.nabi.repository.MemberStudyPaceRepository;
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
	private static final int TITLE_MAX = 100;
	private static final int ITEM_NAME_MAX = 100;
	private static final int SCOPE_MAX = 500;
	private static final int SAVE_BATCH = 100;         // 확정할 때 할 일 수백 개를 이만큼씩 묶어서 저장한다

	// 시간이 안 맞아요: 문제 풀기 · 읽기(정리). 인강은 길이가 정해져 있어 뺀다
	private static final List<String> PACE_KINDS = List.of("PROBLEM", "READ");
	private static final double PACE_MIN = 0.7;
	private static final double PACE_MAX = 1.8;
	private static final double PACE_STEP = 1.15;      // 한 단계에 곱하거나 나누는 값
	// 범위가 바뀌었어요: 단위 → 제목에 쓰는 모양
	private static final Map<String, String> UNIT_FORMAT = Map.of("PAGE", "p.%s", "CHAPTER", "%s단원", "LESSON", "%s과",
			"LECTURE", "%s강", "DAY", "Day %s", "ROUND", "%s회");
	private static final List<String> VERBS = List.of("읽기", "풀기", "듣기", "정리", "암기", "외우기");
	private static final int RANGE_MAX = 1000;
	private static final int STUDY_TITLE_MAX = 30;     // 플랜 만들기의 할 일 제목과 같게

	@Autowired
	private MemberStudyPaceRepository memberStudyPaceRepository;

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
		List<?> minutes = listOf(body, "minutes");
		List<?> items = listOf(body, "items");
		List<?> paces = listOf(body, "paces");
		if (!hasTodo(body)) {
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
		// 2-2) 예상 시간 바꾸기
		for (Object o : minutes) changeMinutes(plan, (Map<?, ?>) o);
		// 2-3) 교재 범위 고치기 · 새 교재
		Map<String, SubjectLearningItem> itemByKey = new HashMap<>();
		for (Object o : items) itemByKey.put(String.valueOf(((Map<?, ?>) o).get("key")), saveItem(plan, (Map<?, ?>) o));
		// 3) 직접 추가. 바뀐 범위의 할 일이면 그 교재의 할 일로 넣는다
		for (Object o : adds) {
			Map<String, Object> one = new LinkedHashMap<>();
			((Map<?, ?>) o).forEach((k, v) -> one.put(String.valueOf(k), v));
			if (one.get("itemKey") == null) {
				planService.addStudy(memberId, one, type);
				continue;
			}
			SubjectLearningItem item = itemByKey.get(String.valueOf(one.get("itemKey")));
			if (item == null) throw new IllegalArgumentException("할 일의 교재를 찾을 수 없습니다");
			addItemStudy(plan, item, one);
		}
		// 4) 제안 넣기
		Set<Long> myPlans = subjectOf(plan).keySet();
		for (Object o : suggests) addSuggest(plan, myPlans, (Map<?, ?>) o);
		// 5) 공부 속도 배율
		for (Object o : paces) savePace(memberId, plan, (Map<?, ?>) o);

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("removed", removes.size());
		result.put("moved", moves.size());
		result.put("added", adds.size());
		result.put("suggested", suggests.size());
		return result;
	}

	private static boolean hasTodo(Map<?, ?> todo) {
		return List.of("removes", "moves", "adds", "suggests", "minutes", "items", "paces").stream()
				.anyMatch(k -> todo.get(k) instanceof List && !((List<?>) todo.get(k)).isEmpty());
	}

	private void changeMinutes(Plan plan, Map<?, ?> m) {
		Long studyId = toLong(m.get("studyId"));
		checkInPlan(plan, studyId);
		Study study = studyRepository.findById(studyId).get();
		if (!Boolean.TRUE.equals(study.getIsActive()) || Boolean.TRUE.equals(study.getChecked())) {
			throw new IllegalArgumentException("이미 끝냈거나 뺀 할 일의 시간은 바꿀 수 없습니다");
		}
		study.setEstMinutes(minutesOf(m.get("minutes")));
	}

	/** itemId가 있으면 그 교재의 범위만 고치고, 없으면 새 교재를 만든다 */
	private SubjectLearningItem saveItem(Plan plan, Map<?, ?> m) {
		String scope = textOf(m.get("scopeText"));
		if (scope.length() > SCOPE_MAX) throw new IllegalArgumentException("범위는 " + SCOPE_MAX + "자까지 쓸 수 있습니다");
		if (m.get("itemId") != null) {
			SubjectLearningItem item = itemInPlan(plan, toLong(m.get("itemId")));
			item.setScopeText(scope.isEmpty() ? null : scope);
			return item;
		}
		String name = textOf(m.get("name"));
		if (name.isEmpty() || name.length() > ITEM_NAME_MAX) throw new IllegalArgumentException("교재 이름은 1자부터 " + ITEM_NAME_MAX + "자까지입니다");
		String itemType = String.valueOf(m.get("itemType"));
		if (!List.of("BOOK", "LECTURE").contains(itemType)) throw new IllegalArgumentException("교재 종류가 올바르지 않습니다: " + itemType);
		SubjectPlan sp = subjectPlan(plan, String.valueOf(m.get("subject")));
		return subjectLearningItemRepository.save(SubjectLearningItem.builder()
				.subjectPlan(sp)
				.itemType(itemType)
				.name(name)
				.scopeText(scope.isEmpty() ? null : scope)
				.sortNo(itemsOf(sp).size())
				.build());
	}

	private void addItemStudy(Plan plan, SubjectLearningItem item, Map<String, Object> m) {
		String title = textOf(m.get("title"));
		if (title.isEmpty() || title.length() > TITLE_MAX) throw new IllegalArgumentException("할 일 제목이 올바르지 않습니다");
		LocalDate day = LocalDate.parse(String.valueOf(m.get("studyDate")));
		if (day.isBefore(LocalDate.now()) || day.isBefore(plan.getStartDate()) || day.isAfter(plan.getEndDate())) {
			throw new IllegalArgumentException("플랜 기간 안의 오늘 이후 날짜만 고를 수 있습니다: " + day);
		}
		studyRepository.save(Study.builder()
				.studyGroupId(item.getItemId())
				.plan(plan)
				.subjectPlan(item.getSubjectPlan())
				.category(item.getItemType())
				.hasProblem(Boolean.TRUE.equals(m.get("hasProblem")))
				.title(title)
				.studyDate(day)
				.estMinutes(minutesOf(m.get("estMinutes")))
				.reason("범위가 바뀌어서 새로 넣은 할 일이에요.")
				.reasonTags("[\"범위 변경\"]")
				.build());
	}

	private void savePace(Long memberId, Plan plan, Map<?, ?> m) {
		String subject = String.valueOf(m.get("subject")), kind = String.valueOf(m.get("kind"));
		subjectPlan(plan, subject);                        // 이 플랜의 과목인지
		if (!PACE_KINDS.contains(kind)) throw new IllegalArgumentException("종류가 올바르지 않습니다: " + kind);
		double factor = m.get("factor") instanceof Number ? ((Number) m.get("factor")).doubleValue() : 0;
		if (factor < PACE_MIN || factor > PACE_MAX) throw new IllegalArgumentException("배율은 " + PACE_MIN + "부터 " + PACE_MAX + "까지입니다");
		MemberStudyPace pace = memberStudyPaceRepository.findByMember_MemberIdAndSubjectCodeAndPaceKind(memberId, subject, kind)
				.orElseGet(() -> MemberStudyPace.builder().member(plan.getMember()).subjectCode(subject).paceKind(kind).build());
		pace.setFactor(BigDecimal.valueOf(factor).setScale(2, RoundingMode.HALF_UP));
		memberStudyPaceRepository.save(pace);
	}

	private static int minutesOf(Object o) {
		int minutes = Integer.parseInt(String.valueOf(o));
		if (minutes < MIN_MINUTES || minutes > MAX_MINUTES) {
			throw new IllegalArgumentException("예상 시간은 " + MIN_MINUTES + "분부터 " + MAX_MINUTES + "분까지입니다");
		}
		return minutes;
	}

	private static String textOf(Object o) {
		return o == null ? "" : String.valueOf(o).trim();
	}

	private static SubjectPlan subjectPlan(Plan plan, String code) {
		SubjectPlan sp = "KOREAN".equals(code) ? plan.getKorSubjectPlan() : "ENGLISH".equals(code) ? plan.getEngSubjectPlan()
				: "MATH".equals(code) ? plan.getMathSubjectPlan() : null;
		if (sp == null) throw new IllegalArgumentException("이 플랜에 없는 과목입니다: " + code);
		return sp;
	}

	private SubjectLearningItem itemInPlan(Plan plan, Long itemId) {
		SubjectLearningItem item = subjectLearningItemRepository.findById(itemId)
				.orElseThrow(() -> new IllegalArgumentException("없는 교재입니다: " + itemId));
		if (!subjectOf(plan).containsKey(item.getSubjectPlan().getSubjectPlanId())) {
			throw new IllegalArgumentException("이 플랜의 교재가 아닙니다: " + itemId);
		}
		return item;
	}

	private List<SubjectLearningItem> itemsOf(SubjectPlan sp) {
		return em.createQuery("select i from SubjectLearningItem i where i.subjectPlan.subjectPlanId = :p order by i.sortNo, i.itemId",
				SubjectLearningItem.class).setParameter("p", sp.getSubjectPlanId()).getResultList();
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
		put(map, plan.getKorSubjectPlan(), "KOREAN");
		put(map, plan.getEngSubjectPlan(), "ENGLISH");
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
		boolean hasTodo = hasTodo(todo);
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
		boolean todayClosed = false;                       // 오늘 할 일을 뒤로 미뤘으면 오늘을 다른 할 일로 다시 채우지 않는다
		int removed = 0, added = 0;
		if (hasTodo) {
			Map<String, Object> one = new LinkedHashMap<>();
			todo.forEach((k, v) -> one.put(String.valueOf(k), v));
			one.put("planId", plan.getPlanId());
			Map<String, Object> done = applyTodo(memberId, type, plan, one);
			removed = (Integer) done.get("removed");
			added = (Integer) done.get("added") + (Integer) done.get("suggested");
			for (Object o : listOf(one, "moves")) {
				Map<?, ?> m = (Map<?, ?>) o;
				Long id = toLong(m.get("studyId"));
				pinned.add(id);
				if (today.equals(dateBefore.get(id)) && LocalDate.parse(String.valueOf(m.get("day"))).isAfter(today)) todayClosed = true;
			}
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
			StructurePlanner.Day day = new StructurePlanner.Day(d, old.minutesOn(d), now.minutesOn(d));
			day.closed = todayClosed && d.equals(today);
			days.put(d, day);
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
			boolean user = isUser(s);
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

	// ───────────────────────── 상황 버튼 (계산만 하고 저장하지 않는다) ─────────────────────────

	@Override
	public Map<String, Object> situation(Long memberId, String type, Map<String, Object> body) throws Exception {
		// 저장하지 않은 수정을 실제로 적용해 놓고 계산한 뒤 모두 되돌린다
		return new TransactionTemplate(transactionManager).execute(status -> {
			try {
				em.unwrap(Session.class).setJdbcBatchSize(SAVE_BATCH);
				Map<String, Object> result = runSituation(memberId, type, body);
				status.setRollbackOnly();
				return result;
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new IllegalStateException(e.getMessage(), e);
			}
		});
	}

	/** 저장하지 않은 수정까지 들어간 지금 플랜 */
	private static final class Now {
		Plan plan;
		Map<Long, String> subjectOf;
		Setting setting;
		LocalDate minDate;                                 // 할 일을 넣을 수 있는 첫날
		List<Study> all;
		final Map<Long, LocalDate> savedDate = new HashMap<>();       // DB에 저장된 값. 화면이 고친 값과 나눠 들고 있는다
		final Map<Long, Integer> savedMinutes = new HashMap<>();
		final Set<Long> savedItems = new HashSet<>();
		final Set<Long> pinned = new HashSet<>();          // 이번에 날짜를 옮긴 할 일
		final Map<String, LocalDate> lastDay = new HashMap<>();       // 과목 → 마지막 공부 날 (내신만)
		final Map<LocalDate, Set<String>> eveOf = new HashMap<>();    // 시험 전날 → 그 시험 과목

		String subject(Study s) {
			return subjectOf.get(s.getSubjectPlan().getSubjectPlanId());
		}
	}

	private Map<String, Object> runSituation(Long memberId, String type, Map<String, Object> body) throws Exception {
		Now now = new Now();
		now.plan = activePlan(memberId, type);
		if (!String.valueOf(now.plan.getPlanId()).equals(String.valueOf(body.get("planId")))) {
			throw new IllegalArgumentException("고치던 플랜이 지금 진행 중인 플랜이 아닙니다");
		}
		now.subjectOf = subjectOf(now.plan);
		now.setting = readSetting(body.get("structure"), settingOf(now.plan));
		LocalDate today = LocalDate.now();
		now.minDate = now.plan.getStartDate().isAfter(today) ? now.plan.getStartDate() : today;
		for (Study s : studies(now.plan, now.plan.getStartDate())) {
			now.savedDate.put(s.getStudyId(), s.getStudyDate());
			now.savedMinutes.put(s.getStudyId(), s.getEstMinutes());
		}
		for (SubjectPlan sp : subjectPlans(now.plan)) for (SubjectLearningItem it : itemsOf(sp)) now.savedItems.add(it.getItemId());

		Map<?, ?> todo = body.get("todo") instanceof Map ? (Map<?, ?>) body.get("todo") : Map.of();
		if (hasTodo(todo)) {
			Map<String, Object> one = new LinkedHashMap<>();
			todo.forEach((k, v) -> one.put(String.valueOf(k), v));
			one.put("planId", now.plan.getPlanId());
			applyTodo(memberId, type, now.plan, one);
			for (Object o : listOf(one, "moves")) now.pinned.add(toLong(((Map<?, ?>) o).get("studyId")));
		}
		now.all = studies(now.plan, now.plan.getStartDate());

		if ("NAESIN".equals(type)) {
			// 과목마다 시험 전날까지만 공부하고, 시험 전날에는 그 시험 과목만 넣는다 (플랜 만들기와 같은 규칙)
			for (Study s : now.all) {
				if (!isUser(s) && !s.getStudyDate().isBefore(now.minDate)) {
					now.lastDay.merge(now.subject(s), s.getStudyDate(), (a, b) -> a.isAfter(b) ? a : b);
				}
			}
			for (Map.Entry<String, LocalDate> e : examDates(now.plan).entrySet()) {
				LocalDate eve = e.getValue().minusDays(1);
				now.lastDay.put(e.getKey(), eve);
				now.eveOf.computeIfAbsent(eve, k -> new HashSet<>()).add(e.getKey());
			}
		}
		switch (String.valueOf(body.get("kind"))) {
		case "LATE": return placeTasks(now, body, true);
		case "TODAY": return placeTasks(now, body, false);
		case "RANGE": return changeRange(memberId, now, body);
		case "PACE": return changePace(memberId, now, body);
		default: throw new IllegalArgumentException("상황이 올바르지 않습니다: " + body.get("kind"));
		}
	}

	private static List<SubjectPlan> subjectPlans(Plan plan) {
		List<SubjectPlan> list = new ArrayList<>();
		if (plan.getKorSubjectPlan() != null) list.add(plan.getKorSubjectPlan());
		if (plan.getEngSubjectPlan() != null) list.add(plan.getEngSubjectPlan());
		if (plan.getMathSubjectPlan() != null) list.add(plan.getMathSubjectPlan());
		return list;
	}

	private static boolean isUser(Study s) {
		return s.getCategory() != null && s.getCategory().startsWith("USER_");
	}

	/** 시험 직전 복습인지 (플랜 만들기가 "교재 이름 복습"으로 제목을 붙인다) */
	private static boolean isReview(Study s) {
		return s.getTitle().endsWith(" 복습");
	}

	/** 순서를 지킬 묶음. 제안 id와 학습 항목 id는 서로 겹칠 수 있어 앞에 종류를 붙인다 */
	private static String groupOf(Study s) {
		return isUser(s) ? "u" + s.getStudyId() : ("SUGGEST".equals(s.getCategory()) ? "s" : "i") + s.getStudyGroupId();
	}

	/** 요일이 정해진 인강의 할 일 id */
	private Set<Long> lectureIds(List<Study> list) {
		Set<Long> itemIds = new HashSet<>(), fixed = new HashSet<>(), out = new HashSet<>();
		for (Study s : list) if ("LECTURE".equals(s.getCategory())) itemIds.add(s.getStudyGroupId());
		for (SubjectLearningItem it : subjectLearningItemRepository.findAllById(itemIds)) {
			if (!parse(it.getLectureDays(), new TypeReference<List<Object>>() {}, List.of()).isEmpty()) fixed.add(it.getItemId());
		}
		for (Study s : list) if ("LECTURE".equals(s.getCategory()) && fixed.contains(s.getStudyGroupId())) out.add(s.getStudyId());
		return out;
	}

	private static List<SituationPlanner.Day> openDays(Now now, LocalDate from) {
		Map<LocalDate, SituationPlanner.Day> days = new TreeMap<>();
		for (LocalDate d = from; !d.isAfter(now.plan.getEndDate()); d = d.plusDays(1)) {
			SituationPlanner.Day day = new SituationPlanner.Day(d, now.setting.minutesOn(d));
			day.only = now.eveOf.get(d);
			days.put(d, day);
		}
		for (Study s : now.all) {
			SituationPlanner.Day day = days.get(s.getStudyDate());
			if (day != null) day.load += s.getEstMinutes();
		}
		return new ArrayList<>(days.values());
	}

	/** 화면의 할 일 모양 (주간 조회와 같다). studyDate와 estMinutes는 저장된 값, nowMinutes는 저장하지 않은 수정까지 넣은 값 */
	private static Map<String, Object> taskView(Now now, Study s) {
		Map<String, Object> one = new LinkedHashMap<>();
		one.put("studyId", s.getStudyId());
		one.put("subject", now.subject(s));
		one.put("category", s.getCategory());
		one.put("hasProblem", s.getHasProblem());
		one.put("originType", s.getSourceSuggest() == null ? null : s.getSourceSuggest().getOriginType());
		one.put("title", s.getTitle());
		one.put("studyDate", now.savedDate.get(s.getStudyId()));
		one.put("estMinutes", now.savedMinutes.get(s.getStudyId()));
		one.put("nowMinutes", s.getEstMinutes());
		one.put("checked", s.getChecked());
		return one;
	}

	private static List<Map<String, Object>> movesView(Now now, Map<Long, LocalDate> moved) {
		List<Map<String, Object>> list = new ArrayList<>();
		for (Study s : now.all) {
			LocalDate day = moved.get(s.getStudyId());
			if (day == null) continue;
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("studyId", s.getStudyId());
			m.put("day", day);
			m.put("task", taskView(now, s));
			list.add(m);
		}
		list.sort(Comparator.comparing((Map<String, Object> m) -> (LocalDate) m.get("day")).thenComparing(m -> (Long) m.get("studyId")));
		return list;
	}

	/**
	 * 밀렸어요(late) · 오늘 시간이 없어요. 고른 할 일을 다시 넣는다.
	 * - 밀린 할 일은 매일 조금씩 더 하면서 순서대로 따라잡는다. 다 따라잡을 때까지는 뒤의 할 일도 함께 밀린다
	 * - 오늘 할 일은 내일부터의 빈 시간에 넣고, 같은 교재의 순서가 바뀌지 않게 뒤의 할 일과 날짜를 바꾼다
	 */
	private Map<String, Object> placeTasks(Now now, Map<String, Object> body, boolean late) {
		LocalDate today = LocalDate.now();
		Map<Long, Study> can = new LinkedHashMap<>();
		for (Study s : now.all) {
			if (Boolean.TRUE.equals(s.getChecked()) || !now.savedDate.containsKey(s.getStudyId())) continue;
			if (late ? s.getStudyDate().isBefore(today) : s.getStudyDate().equals(today)) can.put(s.getStudyId(), s);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		if (!(body.get("ids") instanceof List)) {
			List<Map<String, Object>> tasks = new ArrayList<>();
			for (Study s : can.values()) tasks.add(taskView(now, s));
			result.put("tasks", tasks);
			return result;
		}
		Set<Long> pick = new HashSet<>();
		for (Object o : listOf(body, "ids")) {
			Long id = toLong(o);
			if (!can.containsKey(id)) throw new IllegalArgumentException("옮길 수 없는 할 일입니다: " + id);
			pick.add(id);
		}
		if (pick.isEmpty()) throw new IllegalArgumentException("할 일을 골라 주세요");

		List<SituationPlanner.Day> days = openDays(now, late ? now.minDate : today.plusDays(1));
		Set<Long> lectures = lectureIds(now.all);
		List<SituationPlanner.Task> tasks = new ArrayList<>();
		for (Study s : now.all) {
			Long id = s.getStudyId();
			boolean future = (late ? !s.getStudyDate().isBefore(now.minDate) && !isReview(s) : s.getStudyDate().isAfter(today) && !lectures.contains(id))
					&& !Boolean.TRUE.equals(s.getChecked()) && !isUser(s) && now.savedDate.containsKey(id) && !now.pinned.contains(id);
			if (!pick.contains(id) && !future) continue;
			tasks.add(new SituationPlanner.Task(id, groupOf(s), now.subject(s), lectures.contains(id), s.getStudyDate(), s.getEstMinutes()));
		}
		if (late) {
			result.put("paces", catchUp(now, days, tasks, pick));
			return result;
		}
		for (int extra : new int[] { 0, SituationPlanner.EXTRA }) {
			SituationPlanner.Placed p = SituationPlanner.place(days, tasks, pick, now.lastDay, extra);
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("moves", movesView(now, p.moved));
			one.put("left", p.left);
			result.put(extra == 0 ? "fill" : "extra", one);
		}
		return result;
	}

	/** 밀린 할 일을 따라잡는 방법들. 하루에 더 하는 시간이 적은 것부터 */
	private List<Map<String, Object>> catchUp(Now now, List<SituationPlanner.Day> days, List<SituationPlanner.Task> tasks, Set<Long> pick) {
		LocalDate today = LocalDate.now();
		Map<String, LocalDate> review = new HashMap<>();
		boolean emptied = false;                           // 오늘 할 일을 뒤로 미뤘으면 오늘을 다시 채우지 않는다
		for (Study s : now.all) {
			if (isReview(s) && !s.getStudyDate().isBefore(now.minDate)) {
				review.merge(groupOf(s), s.getStudyDate(), (a, b) -> a.isBefore(b) ? a : b);
			}
			if (today.equals(now.savedDate.get(s.getStudyId())) && s.getStudyDate().isAfter(today)) emptied = true;
		}
		for (SituationPlanner.Day d : days) d.closed = emptied && d.date.equals(today);
		List<Map<String, Object>> list = new ArrayList<>();
		for (SituationPlanner.CatchUp c : SituationPlanner.catchUp(days, tasks, pick, now.lastDay, review)) {
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("per", c.per);
			one.put("moves", movesView(now, c.moved));
			one.put("left", c.left);
			one.put("most", c.most);
			one.put("over", c.over);
			list.add(one);
		}
		return list;
	}

	/** 범위가 바뀌었어요. 늘어난 범위나 새 교재를 할 일로 나눠 빈 시간에 넣는다. 줄이기는 화면에서 남은 할 일을 골라 뺀다 */
	private Map<String, Object> changeRange(Long memberId, Now now, Map<String, Object> body) {
		Map<String, Object> result = new LinkedHashMap<>();
		if (!(body.get("range") instanceof Map)) {
			result.put("items", rangeItems(now));
			return result;
		}

		Map<?, ?> r = (Map<?, ?>) body.get("range");
		String unit = String.valueOf(r.get("unit"));
		if (!UNIT_FORMAT.containsKey(unit)) throw new IllegalArgumentException("단위를 골라 주세요");
		int from = toInt(r.get("from")), to = toInt(r.get("to"));
		if (from < 1 || to < from || to - from >= RANGE_MAX || to > 9999) throw new IllegalArgumentException("범위의 숫자를 확인해 주세요");

		String subject, name, verb;
		boolean problem, lecture;
		LocalDate after = now.minDate;                     // 있던 교재면 남은 할 일을 다 한 뒤에 넣는다 (시험 직전 복습은 빼고 본다)
		LocalDate review = null;                           // 그 뒤에 처음 복습하는 날. 새 범위는 되도록 그 전에 끝낸다
		if (r.get("itemId") != null) {
			SubjectLearningItem item = itemInPlan(now.plan, toLong(r.get("itemId")));
			subject = now.subjectOf.get(item.getSubjectPlan().getSubjectPlanId());
			name = item.getName();
			lecture = "LECTURE".equals(item.getItemType());
			verb = lecture ? "듣기" : "정리";
			problem = false;
			for (Study s : now.all) {                      // 있던 할 일의 말투를 따른다
				if (!groupOf(s).equals("i" + item.getItemId())) continue;
				String last = s.getTitle().substring(s.getTitle().lastIndexOf(' ') + 1);
				if (VERBS.contains(last)) {
					verb = last;
					problem = Boolean.TRUE.equals(s.getHasProblem());
				}
				if (!Boolean.TRUE.equals(s.getChecked()) && !isReview(s) && s.getStudyDate().isAfter(after)) after = s.getStudyDate();
			}
			for (Study s : now.all) {
				if (groupOf(s).equals("i" + item.getItemId()) && isReview(s) && s.getStudyDate().isAfter(after)
						&& (review == null || s.getStudyDate().isBefore(review))) review = s.getStudyDate();
			}
		} else {
			subject = String.valueOf(r.get("subject"));
			subjectPlan(now.plan, subject);
			name = textOf(r.get("name"));
			if (name.isEmpty()) throw new IllegalArgumentException("교재 이름을 적어 주세요");
			lecture = "LECTURE".equals(r.get("bookKind"));
			problem = "PROBLEM".equals(r.get("bookKind"));
			verb = lecture ? "듣기" : problem ? "풀기" : "DAY".equals(unit) ? "암기" : "읽기";
		}
		int per = toInt(r.get("per"));
		if (per == 0) {                                    // 학생이 안 정했으면 플랜 만들기와 같은 어림에 배율을 곱한다
			String one = String.format(UNIT_FORMAT.get(unit), 1);
			per = PlanMakeServiceImpl.needMinutes(one, Map.of("bookKind", problem ? "문제집" : "교과서·개념서"));
			if (!lecture) per = Math.max(1, (int) Math.round(per * paces(memberId).getOrDefault(subject + "|" + (problem ? "PROBLEM" : "READ"), 1.0)));
		}
		if (per < 1 || per > MAX_MINUTES) throw new IllegalArgumentException("하나에 걸리는 시간을 확인해 주세요");

		boolean split = "CHAPTER".equals(unit) || "LESSON".equals(unit);
		List<SituationPlanner.Day> days = openDays(now, now.minDate);
		LocalDate last = now.lastDay.get(subject);
		result.put("per", per);
		for (int extra : new int[] { 0, SituationPlanner.EXTRA }) {
			SituationPlanner.Filled f = null;
			if (review != null) {
				LocalDate end = review.minusDays(1);
				f = SituationPlanner.fill(days, subject, after, last != null && last.isBefore(end) ? last : end, from, to, per, split, extra);
			}
			if (f == null || f.next <= to) f = SituationPlanner.fill(days, subject, after, last, from, to, per, split, extra);
			// 뒤에 자리가 모자라면 시작하는 날을 하루씩만 앞당긴다. 앞의 진도와 되도록 덜 겹치게
			for (LocalDate start = after.minusDays(1); f.next <= to && !start.isBefore(now.minDate); start = start.minusDays(1)) {
				SituationPlanner.Filled g = SituationPlanner.fill(days, subject, start, last, from, to, per, split, extra);
				if (g.next > f.next) f = g;
			}
			List<Map<String, Object>> tasks = new ArrayList<>();
			for (SituationPlanner.Chunk c : f.chunks) {
				Map<String, Object> t = new LinkedHashMap<>();
				t.put("title", rangeTitle(name, unitText(unit, c.from, c.to) + (c.parts > 1 ? " " + c.part + "/" + c.parts : ""), verb));
				t.put("subject", subject);
				t.put("studyDate", c.date);
				t.put("estMinutes", c.minutes);
				t.put("hasProblem", problem);
				tasks.add(t);
			}
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("tasks", tasks);
			one.put("rangeText", f.next == from ? null : unitText(unit, from, f.next - 1));
			one.put("leftText", f.next > to ? null : unitText(unit, f.next, to));
			result.put(extra == 0 ? "fill" : "extra", one);
		}
		return result;
	}

	/** 이 플랜의 교재와, 교재마다 남은 할 일 */
	private List<Map<String, Object>> rangeItems(Now now) {
		List<Map<String, Object>> list = new ArrayList<>();
		for (SubjectPlan sp : subjectPlans(now.plan)) {
			for (SubjectLearningItem it : itemsOf(sp)) {
				if ("GENERAL".equals(it.getItemType()) || !now.savedItems.contains(it.getItemId())) continue;
				List<Map<String, Object>> remain = new ArrayList<>();
				for (Study s : now.all) {
					if (!groupOf(s).equals("i" + it.getItemId()) || Boolean.TRUE.equals(s.getChecked())
							|| !now.savedDate.containsKey(s.getStudyId())) continue;
					Map<String, Object> t = taskView(now, s);
					t.put("nowDate", s.getStudyDate());
					remain.add(t);
				}
				Map<String, Object> one = new LinkedHashMap<>();
				one.put("itemId", it.getItemId());
				one.put("subject", now.subjectOf.get(sp.getSubjectPlanId()));
				one.put("itemType", it.getItemType());
				one.put("name", it.getName());
				one.put("scopeText", it.getScopeText());
				one.put("remain", remain);
				list.add(one);
			}
		}
		return list;
	}

	private static String unitText(String unit, int from, int to) {
		return String.format(UNIT_FORMAT.get(unit), from == to ? "" + from : from + "~" + to);
	}

	private static String rangeTitle(String name, String range, String verb) {
		String tail = " " + range + " " + verb;
		int room = Math.max(1, STUDY_TITLE_MAX - tail.length());
		return (name.length() <= room ? name : name.substring(0, room).trim()) + tail;
	}

	/** "과목|종류" → 배율. 저장한 것이 없으면 빠져 있다. 읽지 못하면 모두 1배로 본다 */
	private Map<String, Double> paces(Long memberId) {
		Map<String, Double> map = new HashMap<>();
		try {
			for (MemberStudyPace p : memberStudyPaceRepository.findByMember_MemberId(memberId)) {
				map.put(p.getSubjectCode() + "|" + p.getPaceKind(), p.getFactor().doubleValue());
			}
		} catch (RuntimeException e) {
			System.out.println("[pace] 배율을 읽지 못해 1배로 계산함: " + e.getMessage());
		}
		return map;
	}

	/**
	 * 시간이 안 맞아요. 고른 과목 · 종류의 남은 할 일 시간을 늘리거나 줄이고 배율을 구한다.
	 * 시간이 늘어 하루를 넘치는 날만 다른 날로 옮긴다 (StructurePlanner). 인강 · 학습 제안 · 직접 넣은 할 일의 시간은 바꾸지 않는다
	 */
	private Map<String, Object> changePace(Long memberId, Now now, Map<String, Object> body) {
		Map<String, Double> factors = paces(memberId);
		Map<String, List<Study>> byPace = new LinkedHashMap<>();
		for (String code : now.subjectOf.values()) for (String kind : PACE_KINDS) byPace.put(code + "|" + kind, new ArrayList<>());
		for (Study s : now.all) {
			if (Boolean.TRUE.equals(s.getChecked()) || isUser(s) || s.getStudyDate().isBefore(now.minDate)
					|| "SUGGEST".equals(s.getCategory()) || "LECTURE".equals(s.getCategory())
					|| !now.savedDate.containsKey(s.getStudyId())) continue;
			byPace.get(now.subject(s) + "|" + (Boolean.TRUE.equals(s.getHasProblem()) ? "PROBLEM" : "READ")).add(s);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		if (body.get("step") == null) {
			List<Map<String, Object>> list = new ArrayList<>();
			for (Map.Entry<String, List<Study>> e : byPace.entrySet()) {
				String[] k = e.getKey().split("\\|");
				Map<String, Object> one = new LinkedHashMap<>();
				one.put("subject", k[0]);
				one.put("kind", k[1]);
				one.put("count", e.getValue().size());
				one.put("minutes", e.getValue().stream().mapToInt(Study::getEstMinutes).sum());
				one.put("factor", factors.getOrDefault(e.getKey(), 1.0));
				list.add(one);
			}
			result.put("paces", list);
			return result;
		}

		int step = toInt(body.get("step"));
		if (step == 0 || Math.abs(step) > 2) throw new IllegalArgumentException("얼마나 다른지 골라 주세요");
		String key = body.get("subject") + "|" + body.get("pace");
		List<Study> targets = byPace.get(key);
		if (targets == null) throw new IllegalArgumentException("과목과 종류를 골라 주세요");
		double was = factors.getOrDefault(key, 1.0);
		double factor = Math.round(Math.min(PACE_MAX, Math.max(PACE_MIN, was * Math.pow(PACE_STEP, step))) * 100) / 100.0;
		Map<Long, Integer> minutes = new HashMap<>();      // 시간이 바뀌는 할 일 → 새 분
		int sumBefore = 0, sumAfter = 0;
		for (Study s : targets) {
			int m = paceMinutes(s.getEstMinutes(), factor / was);
			if (m != s.getEstMinutes()) minutes.put(s.getStudyId(), m);
			sumBefore += s.getEstMinutes();
			sumAfter += m;
		}

		// 넘치는 날 덜어 내기. 원래 넘쳐 있던 만큼은 그대로 둔다
		Map<LocalDate, StructurePlanner.Day> days = new LinkedHashMap<>();
		Map<LocalDate, Integer> capOf = new HashMap<>();
		for (SituationPlanner.Day d : openDays(now, now.minDate)) {
			int cap = Math.max(d.minutes, d.load);
			StructurePlanner.Day day = new StructurePlanner.Day(d.date, cap + 1, cap);   // 시간이 줄어든 날로 알려 줘야 cap까지만 채운다
			day.only = d.only;
			days.put(d.date, day);
			capOf.put(d.date, cap);
		}
		Set<Long> lectures = lectureIds(now.all);
		List<StructurePlanner.Task> tasks = new ArrayList<>();
		Map<Long, LocalDate> dateOf = new HashMap<>();
		for (Study s : now.all) {
			StructurePlanner.Day day = days.get(s.getStudyDate());
			if (day == null) continue;
			Long id = s.getStudyId();
			int m = minutes.getOrDefault(id, s.getEstMinutes());
			if (Boolean.TRUE.equals(s.getChecked()) || isUser(s) || now.pinned.contains(id) || !now.savedDate.containsKey(id)) {
				day.fixed += m;
				continue;
			}
			tasks.add(new StructurePlanner.Task(id, groupOf(s), now.subject(s), lectures.contains(id), false, s.getStudyDate(), m));
			dateOf.put(id, s.getStudyDate());
		}
		StructurePlanner.plan(new ArrayList<>(days.values()), tasks, Map.of(), now.lastDay);
		Map<Long, LocalDate> moved = new LinkedHashMap<>();
		Map<LocalDate, Integer> load = new TreeMap<>();
		for (StructurePlanner.Day d : days.values()) load.put(d.date, d.fixed);
		for (StructurePlanner.Task t : tasks) {
			load.merge(t.date, t.minutes, Integer::sum);
			if (!t.date.equals(dateOf.get(t.id))) moved.put(t.id, t.date);
		}
		List<Map<String, Object>> over = new ArrayList<>();
		for (Map.Entry<LocalDate, Integer> e : load.entrySet()) {
			if (e.getValue() <= capOf.get(e.getKey())) continue;
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("date", e.getKey());
			m.put("minutes", e.getValue() - now.setting.minutesOn(e.getKey()));
			over.add(m);
		}
		List<Map<String, Object>> changed = new ArrayList<>();
		for (Study s : targets) {
			Integer m = minutes.get(s.getStudyId());
			if (m == null) continue;
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("studyId", s.getStudyId());
			one.put("minutes", m);
			one.put("task", taskView(now, s));
			changed.add(one);
		}
		result.put("factorBefore", was);
		result.put("factor", factor);
		result.put("minutesBefore", sumBefore);
		result.put("minutesAfter", sumAfter);
		result.put("minutes", changed);
		result.put("moves", movesView(now, moved));
		result.put("over", over);                          // 다른 날로 옮겨도 공부 시간을 넘기는 날
		return result;
	}

	/** 배율을 곱한 시간(5분 단위). 짧은 할 일은 반올림하면 그대로일 수 있어, 늘리거나 줄일 때 적어도 5분은 바꾼다 */
	static int paceMinutes(int minutes, double ratio) {
		int m = (int) Math.round(minutes * ratio / 5) * 5;
		if (ratio > 1) m = Math.max(m, minutes + 5);
		else if (ratio < 1) m = Math.min(m, minutes - 5);
		else m = minutes;
		return Math.max(MIN_MINUTES, Math.min(MAX_MINUTES, m));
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
