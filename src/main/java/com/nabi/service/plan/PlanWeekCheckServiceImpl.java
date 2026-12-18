package com.nabi.service.plan;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.Plan;
import com.nabi.entity.PlanSuggestion;
import com.nabi.entity.PlanWeekCheck;
import com.nabi.entity.Study;
import com.nabi.entity.SubjectLearningItem;
import com.nabi.entity.SubjectPlan;
import com.nabi.repository.PlanRepository;
import com.nabi.repository.PlanWeekCheckRepository;
import com.nabi.repository.SubjectLearningItemRepository;
import com.nabi.util.PythonClient;

/**
 * 월요일 주간 점검.
 * - show: 이번 주(월요일 기준) 점검이 없으면 지난주 할 일로 입력을 모아 파이썬 /weekCheck를 부르고 PENDING으로 저장한다
 * - apply: 고른 제안만 적용 (RATIO 비율 바꾸기, ADD 제안 넣기, DROP 제안 빼기, CARRY 못 끝낸 할 일 옮기기)
 * - keep: 아무것도 바꾸지 않고 끝낸다
 * 상태(plan_week_check.status): PENDING → APPLIED 또는 KEPT
 */
@Service
public class PlanWeekCheckServiceImpl implements PlanWeekCheckService {

	@Autowired
	private PlanRepository planRepository;

	@Autowired
	private PlanWeekCheckRepository planWeekCheckRepository;

	@Autowired
	private SubjectLearningItemRepository subjectLearningItemRepository;

	@Autowired
	private PythonClient pythonClient;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@PersistenceContext
	private EntityManager em;

	/** 시험용: application.properties에 nabi.weekcheck.today=2026-12-14 처럼 적으면 그날을 오늘로 본다. 비우면 실제 오늘 */
	@Value("${nabi.weekcheck.today:}")
	private String testToday;

	private static final ObjectMapper OM = new ObjectMapper();
	private static final List<String> SUBJECT_ORDER = List.of("KOREAN", "ENGLISH", "MATH");
	private static final Map<String, String> SUBJECT_NAME = Map.of("KOREAN", "국어", "ENGLISH", "영어", "MATH", "수학");
	private static final String[] WEEKDAY_KO = { "월", "화", "수", "목", "금", "토", "일" };

	private static final int MAX_ITEMS_PER_SUBJECT = 3;   // 과목마다 AI에게 보내는 진도 항목 수 (변화가 큰 순)
	private static final int MAX_ADD_CANDIDATES = 5;      // 넣을 수 있는 제안 재료 수
	private static final int SUGGEST_MINUTES = 30;        // 넣는 제안 하나가 받는 분 (플랜 만들기의 SUGGEST_MINUTES와 같음)
	private static final int MIN_MINUTES = 5;             // 비율을 바꿔 할 일 시간을 줄여도 이 아래로는 안 내린다
	private static final List<String> APPLY_ORDER = List.of("RATIO", "DROP", "ADD", "CARRY");

	/** 같은 플랜의 점검 만들기·적용은 한 번에 하나만 (StrictMode로 두 번 불려도 AI 호출과 저장이 한 번) */
	private static final Map<Long, Object> LOCKS = new ConcurrentHashMap<>();

	// ───────────────────────── 공통 ─────────────────────────

	private LocalDate today() {
		return testToday == null || testToday.isBlank() ? LocalDate.now() : LocalDate.parse(testToday.trim());
	}

	private static LocalDate mondayOf(LocalDate d) {
		return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
	}

	private static void checkType(String type) {
		if (!"NAESIN".equals(type) && !"JEONGSI".equals(type)) {
			throw new IllegalArgumentException("플랜 종류가 올바르지 않습니다: " + type);
		}
	}

	private static String json(Object o) {
		try {
			return OM.writeValueAsString(o);
		} catch (Exception e) {
			throw new IllegalStateException("JSON 변환 실패", e);
		}
	}

	private static <T> T parse(String s, TypeReference<T> type, T empty) {
		if (s == null || s.isBlank()) return empty;
		try {
			return OM.readValue(s, type);
		} catch (Exception e) {
			return empty;
		}
	}

	private static String md(LocalDate d) {
		return d.getMonthValue() + "/" + d.getDayOfMonth();
	}

	private static int pct(long part, long total) {
		return total == 0 ? 0 : (int) Math.round(part * 100.0 / total);
	}

	private static boolean isSuggest(Study s) {
		return "SUGGEST".equals(s.getCategory());
	}

	private static boolean isUser(Study s) {
		return s.getCategory() != null && s.getCategory().startsWith("USER_");
	}

	/** 과목 플랜 id → 과목 코드 (국영수 순, 없는 과목은 빠진다) */
	private static Map<Long, String> subjectOf(Plan plan) {
		Map<Long, String> m = new LinkedHashMap<>();
		if (plan.getKorSubjectPlan() != null) m.put(plan.getKorSubjectPlan().getSubjectPlanId(), "KOREAN");
		if (plan.getEngSubjectPlan() != null) m.put(plan.getEngSubjectPlan().getSubjectPlanId(), "ENGLISH");
		if (plan.getMathSubjectPlan() != null) m.put(plan.getMathSubjectPlan().getSubjectPlanId(), "MATH");
		return m;
	}

	private static String codeOf(Study s, Map<Long, String> subjectOf) {
		return subjectOf.get(s.getSubjectPlan().getSubjectPlanId());
	}

	private static int dayMinutes(Plan p, LocalDate d) {
		switch (d.getDayOfWeek()) {
			case MONDAY: return p.getMonMinutes();
			case TUESDAY: return p.getTueMinutes();
			case WEDNESDAY: return p.getWedMinutes();
			case THURSDAY: return p.getThuMinutes();
			case FRIDAY: return p.getFriMinutes();
			case SATURDAY: return p.getSatMinutes();
			default: return p.getSunMinutes();
		}
	}

	/** 3단계에서 뺀 요일·기간이면 true. excluded_dates = {"weekdays":["토"], "ranges":[{"start","end"}]} */
	private static boolean isOff(Plan p, LocalDate d) {
		Map<String, Object> ex = parse(p.getExcludedDates(), new TypeReference<Map<String, Object>>() {}, Map.of());
		Object wds = ex.get("weekdays");
		if (wds instanceof List && ((List<?>) wds).contains(WEEKDAY_KO[d.getDayOfWeek().getValue() - 1])) return true;
		Object ranges = ex.get("ranges");
		if (ranges instanceof List) {
			for (Object o : (List<?>) ranges) {
				if (!(o instanceof Map)) continue;
				Object s = ((Map<?, ?>) o).get("start"), e = ((Map<?, ?>) o).get("end");
				if (s == null || e == null) continue;
				if (!d.isBefore(LocalDate.parse(String.valueOf(s))) && !d.isAfter(LocalDate.parse(String.valueOf(e)))) return true;
			}
		}
		return false;
	}

	/** 이번 주에 할 일을 넣을 수 있는 날: 오늘(또는 플랜 시작일)부터 일요일(또는 플랜 마지막 날)까지, 뺀 날과 0분인 날 제외 */
	private static List<LocalDate> openDays(Plan p, LocalDate today, LocalDate monday) {
		LocalDate from = today.isAfter(monday) ? today : monday;
		if (p.getStartDate().isAfter(from)) from = p.getStartDate();
		LocalDate to = monday.plusDays(6);
		if (p.getEndDate().isBefore(to)) to = p.getEndDate();
		List<LocalDate> days = new ArrayList<>();
		for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
			if (!isOff(p, d) && dayMinutes(p, d) > 0) days.add(d);
		}
		return days;
	}

	/** 날짜별 남는 분 = 그날 공부 시간 - 이미 있는 할 일 분 */
	private static Map<LocalDate, Integer> spareOf(Plan p, List<LocalDate> days, List<Study> active) {
		Map<LocalDate, Integer> spare = new LinkedHashMap<>();
		for (LocalDate d : days) spare.put(d, dayMinutes(p, d));
		for (Study s : active) {
			if (spare.containsKey(s.getStudyDate())) spare.merge(s.getStudyDate(), -s.getEstMinutes(), Integer::sum);
		}
		return spare;
	}

	/**
	 * 넣을 날: 남는 분이 가장 많은 날 (같으면 이른 날).
	 * 플랜 만들기가 하루 시간을 꽉 채워 배분하므로 남는 시간이 없는 경우가 많다. 그때도 가장 덜 찬 날에 넣고, 넘친 날은 화면에 알린다.
	 * 넣을 수 있는 날이 하나도 없을 때만 null
	 */
	private static LocalDate roomiest(Map<LocalDate, Integer> spare) {
		LocalDate best = null;
		for (Map.Entry<LocalDate, Integer> e : spare.entrySet()) {
			if (best == null || e.getValue() > spare.get(best)) best = e.getKey();
		}
		return best;
	}

	/** 하루 공부 시간을 allow분 넘게 초과한 날 안내: "12/14 +45분" */
	private static List<String> overDays(Map<LocalDate, Integer> spare, int allow) {
		List<String> out = new ArrayList<>();
		for (Map.Entry<LocalDate, Integer> e : spare.entrySet()) {
			if (e.getValue() < -allow) out.add(md(e.getKey()) + " +" + (-e.getValue()) + "분");
		}
		return out;
	}

	private List<Study> activeStudies(Long planId) {
		return em.createQuery("select s from Study s where s.plan.planId = :p and s.isActive = true order by s.studyDate, s.studyId", Study.class)
				.setParameter("p", planId)
				.getResultList();
	}

	/**
	 * 못 끝낸 할 일 옮기기 계산 (저장하지 않는다). 규칙은 CarryPlanner 참고
	 * @param want 지난주에 못 한 할 일 id. 이 할 일과 오늘 이후의 안 한 할 일만 움직인다. 학생이 직접 넣은 앞으로의 할 일은 그대로 둔다
	 */
	private CarryPlanner.Result planCarry(Plan plan, LocalDate today, List<Study> active, Set<Long> want) {
		Map<LocalDate, CarryPlanner.Day> days = new LinkedHashMap<>();
		LocalDate from = plan.getStartDate().isAfter(today) ? plan.getStartDate() : today;
		for (LocalDate d = from; !d.isAfter(plan.getEndDate()); d = d.plusDays(1)) {
			days.put(d, new CarryPlanner.Day(d, isOff(plan, d) ? 0 : dayMinutes(plan, d)));
		}
		List<CarryPlanner.Task> tasks = new ArrayList<>();
		for (Study s : active) {
			String subject = String.valueOf(s.getSubjectPlan().getSubjectPlanId());
			CarryPlanner.Day day = days.get(s.getStudyDate());
			if (day != null) day.subjects.add(subject);
			boolean wanted = want.contains(s.getStudyId());
			if (!wanted && day == null) continue;
			if (!wanted && (s.getChecked() || isUser(s))) {
				day.fixed += s.getEstMinutes();
				continue;
			}
			// 묶음 id는 제안이면 제안 id, 아니면 학습 항목 id라 서로 겹칠 수 있어 앞에 종류를 붙인다
			String group = isUser(s) ? "u" + s.getStudyId() : (isSuggest(s) ? "s" : "i") + s.getStudyGroupId();
			tasks.add(new CarryPlanner.Task(s.getStudyId(), group, subject, s.getStudyDate(), s.getEstMinutes()));
		}
		// 내신은 과목마다 시험 전날까지만 할 일이 있다. 그날을 넘겨 밀지 않는다 (뺀 할 일의 날짜까지 본다)
		boolean naesin = "NAESIN".equals(plan.getPlanType());
		Map<String, LocalDate> lastDay = new HashMap<>();
		if (naesin) {
			for (Object[] row : em.createQuery("select s.subjectPlan.subjectPlanId, max(s.studyDate) from Study s where s.plan.planId = :p group by s.subjectPlan.subjectPlanId", Object[].class)
					.setParameter("p", plan.getPlanId()).getResultList()) {
				lastDay.put(String.valueOf(row[0]), (LocalDate) row[1]);
			}
		}
		return CarryPlanner.plan(new ArrayList<>(days.values()), tasks, lastDay, naesin);
	}

	private static Map<String, Integer> ratioOf(Plan plan, Map<Long, String> subjectOf) {
		Map<String, Integer> raw = parse(plan.getRatioPct(), new TypeReference<Map<String, Integer>>() {}, Map.of());
		Map<String, Integer> out = new LinkedHashMap<>();
		for (String code : subjectOf.values()) out.put(code, raw.getOrDefault(code, 0));
		return out;
	}

	private Plan activePlan(Long memberId, String type) {
		return planRepository.selectActivePlan(memberId, type)
				.orElseThrow(() -> new IllegalArgumentException("진행 중인 플랜이 없습니다"));
	}

	private <T> T inTx(java.util.function.Supplier<T> work) {
		return new TransactionTemplate(transactionManager).execute(status -> work.get());
	}

	// ───────────────────────── 점검을 열어야 하는지 ─────────────────────────

	@Override
	public boolean isDue(Long planId, LocalDate planStart, LocalDate planEnd) {
		LocalDate monday = mondayOf(today());
		if (!planStart.isBefore(monday) || planEnd.isBefore(monday)) return false;   // 지난주가 플랜 밖 (첫 주, 끝난 플랜)
		return planWeekCheckRepository.findFirstByPlan_PlanIdAndWeekStartOrderByCheckIdDesc(planId, monday)
				.map(c -> "PENDING".equals(c.getStatus()))
				.orElse(true);
	}

	// ───────────────────────── 화면 데이터 (없으면 만들기) ─────────────────────────

	@Override
	public Map<String, Object> show(Long memberId, String type) throws Exception {
		checkType(type);
		Plan plan = activePlan(memberId, type);
		LocalDate today = today();
		LocalDate monday = mondayOf(today);

		if (!plan.getStartDate().isBefore(monday) || plan.getEndDate().isBefore(monday)) {
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("available", false);
			out.put("planType", type);
			out.put("weekStart", monday);
			out.put("planStartDate", plan.getStartDate());
			// 첫 점검일: 플랜 시작 다음 월요일
			out.put("firstCheckDate", mondayOf(plan.getStartDate()).plusDays(7));
			return out;
		}

		Object lock = LOCKS.computeIfAbsent(plan.getPlanId(), k -> new Object());
		synchronized (lock) {
			Optional<PlanWeekCheck> found = planWeekCheckRepository.findFirstByPlan_PlanIdAndWeekStartOrderByCheckIdDesc(plan.getPlanId(), monday);
			PlanWeekCheck check = found.isPresent() ? found.get() : create(plan, today, monday);
			return view(plan, check, today);
		}
	}

	/** 지난주 결과를 모아 AI로 조정 제안을 만들고 PENDING으로 저장한다 */
	private PlanWeekCheck create(Plan plan, LocalDate today, LocalDate monday) {
		String type = plan.getPlanType();
		LocalDate lastMon = monday.minusDays(7), lastSun = monday.minusDays(1), sunday = monday.plusDays(6);
		Map<Long, String> subjectOf = subjectOf(plan);
		List<String> codes = new ArrayList<>(subjectOf.values());
		List<Study> all = activeStudies(plan.getPlanId());

		// 1) 지난주 숫자: 체크한 할 일, 제안 할 일, 직접 넣은 할 일, 과목별 체크 비율
		List<Study> last = new ArrayList<>();
		for (Study s : all) {
			if (!s.getStudyDate().isBefore(lastMon) && !s.getStudyDate().isAfter(lastSun)) last.add(s);
		}
		Map<String, Object> stats = new LinkedHashMap<>();
		stats.put("checked", last.stream().filter(Study::getChecked).count());
		stats.put("total", last.size());
		stats.put("suggestChecked", last.stream().filter(s -> isSuggest(s) && s.getChecked()).count());
		stats.put("suggestTotal", last.stream().filter(PlanWeekCheckServiceImpl::isSuggest).count());
		stats.put("userChecked", last.stream().filter(s -> isUser(s) && s.getChecked()).count());
		stats.put("userTotal", last.stream().filter(PlanWeekCheckServiceImpl::isUser).count());

		List<Map<String, Object>> subjectRates = new ArrayList<>();
		Map<String, Integer> rateOf = new HashMap<>();
		for (String code : codes) {
			long total = last.stream().filter(s -> code.equals(codeOf(s, subjectOf))).count();
			long checked = last.stream().filter(s -> code.equals(codeOf(s, subjectOf)) && s.getChecked()).count();
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("subject", code);
			one.put("checked", checked);
			one.put("total", total);
			one.put("rate", total == 0 ? null : pct(checked, total));
			subjectRates.add(one);
			rateOf.put(code, pct(checked, total));
		}

		// 2) 항목별 진도: 교재·범위 항목(study_group_id = 학습 항목 id)마다, 지난주에 할 일이 있었던 것만
		//    progressFrom = 지난주 전까지 체크한 비율, progressTo = 지난주까지 체크한 비율. 지난주에 처음 시작했으면 progressFrom = null
		Map<Long, List<Study>> groups = new LinkedHashMap<>();
		for (Study s : all) {
			if (isSuggest(s) || isUser(s)) continue;
			groups.computeIfAbsent(s.getStudyGroupId(), k -> new ArrayList<>()).add(s);
		}
		Map<String, List<Map<String, Object>>> itemsOf = new LinkedHashMap<>();
		Map<String, Set<String>> namesOf = new HashMap<>();
		List<String> examRange = new ArrayList<>();
		for (Map.Entry<Long, List<Study>> g : groups.entrySet()) {
			List<Study> list = g.getValue();
			String code = codeOf(list.get(0), subjectOf);
			if (code == null) continue;
			LocalDate first = list.get(0).getStudyDate();            // 날짜순으로 읽었으니 첫 줄이 가장 이른 날
			String name = subjectLearningItemRepository.findById(g.getKey()).map(SubjectLearningItem::getName).orElse(list.get(0).getTitle());
			if (name == null || name.isBlank()) name = list.get(0).getTitle();

			// 이번 주에 처음 시작하는 항목 = 새로 시작한 시험 범위 (내신)
			if ("NAESIN".equals(type) && !first.isBefore(monday) && !first.isAfter(sunday) && !examRange.contains(name)) examRange.add(name);

			boolean inLast = list.stream().anyMatch(s -> !s.getStudyDate().isBefore(lastMon) && !s.getStudyDate().isAfter(lastSun));
			if (!inLast) continue;
			if (!namesOf.computeIfAbsent(code, k -> new HashSet<>()).add(name)) continue;   // 같은 이름은 한 줄만 (AI 검증이 이름으로 찾는다)
			long total = list.size();
			Integer from = first.isBefore(lastMon)
					? pct(list.stream().filter(s -> s.getChecked() && s.getStudyDate().isBefore(lastMon)).count(), total)
					: null;
			int to = pct(list.stream().filter(s -> s.getChecked() && !s.getStudyDate().isAfter(lastSun)).count(), total);
			Map<String, Object> item = new LinkedHashMap<>();
			item.put("name", name);
			item.put("progressFrom", from);
			item.put("progressTo", to);
			itemsOf.computeIfAbsent(code, k -> new ArrayList<>()).add(item);
		}
		for (List<Map<String, Object>> items : itemsOf.values()) {
			items.sort(Comparator.comparingInt((Map<String, Object> m) -> {
				Integer f = (Integer) m.get("progressFrom");
				return (Integer) m.get("progressTo") - (f == null ? 0 : f);
			}).reversed());
			while (items.size() > MAX_ITEMS_PER_SUBJECT) items.remove(items.size() - 1);
		}

		// 3) 비율: 지금 비율과 한계 (플랜 만들기 2단계와 같은 한계)
		Map<String, Integer> ratioNow = ratioOf(plan, subjectOf);
		int n = codes.size();
		int minPct = n == 3 ? 15 : n == 2 ? 20 : 100;
		int maxPct = n == 3 ? 40 : n == 2 ? 60 : 100;

		// 4) 뺄 수 있는 제안: 일정에 넣은(ADDED) 제안 중 오늘 이후에 안 한 할 일이 남은 것. 학생이 메모를 단 제안은 직접 손댄 것으로 보고 뺀다
		Map<Long, List<Study>> bySuggest = new LinkedHashMap<>();
		for (Study s : all) {
			if (isSuggest(s) && s.getSourceSuggest() != null) bySuggest.computeIfAbsent(s.getSourceSuggest().getSuggestId(), k -> new ArrayList<>()).add(s);
		}
		List<Map<String, Object>> droppable = new ArrayList<>();
		Map<String, Object[]> dropInfo = new HashMap<>();   // taskId → { 제안, 뺄 할 일 id 목록 }
		for (Map.Entry<Long, List<Study>> e : bySuggest.entrySet()) {
			PlanSuggestion ps = e.getValue().get(0).getSourceSuggest();
			if (!"ADDED".equals(ps.getStatus())) continue;
			if (e.getValue().stream().anyMatch(s -> s.getMemo() != null)) continue;
			List<Study> future = new ArrayList<>();
			for (Study s : e.getValue()) if (!s.getChecked() && !s.getStudyDate().isBefore(today)) future.add(s);
			if (future.isEmpty()) continue;
			long done = e.getValue().stream().filter(Study::getChecked).count();
			String code = codeOf(e.getValue().get(0), subjectOf);
			StringBuilder dates = new StringBuilder();
			for (Study s : future) dates.append(dates.length() == 0 ? "" : ", ").append(md(s.getStudyDate()));
			String taskId = "t" + ps.getSuggestId();
			Map<String, Object> d = new LinkedHashMap<>();
			d.put("taskId", taskId);
			d.put("subject", SUBJECT_NAME.get(code));
			d.put("title", ps.getTitle());
			d.put("reasonHint", "제안 할 일 " + e.getValue().size() + "개 중 " + done + "개 체크 · 남은 날 " + dates
					+ " · " + SUBJECT_NAME.get(code) + " 지난주 체크 " + rateOf.get(code) + "%");
			droppable.add(d);
			List<Long> ids = new ArrayList<>();
			for (Study s : future) ids.add(s.getStudyId());
			dropInfo.put(taskId, new Object[] { ps, ids, code });
		}

		// 5) 넣을 수 있는 제안: 플랜을 만들 때 제안 칸에만 둔(OFFERED) 제안. 제목과 설명은 그때 6번 프롬프트가 쓴 것을 그대로 쓴다
		Map<String, Object[]> addInfo = new HashMap<>();    // seedId → { 제안, 과목 코드 }
		List<Map<String, Object>> addCandidates = new ArrayList<>();
		if (!subjectOf.isEmpty()) {
			List<PlanSuggestion> offered = em.createQuery(
					"select ps from PlanSuggestion ps where ps.subjectPlan.subjectPlanId in :ids and ps.status = 'OFFERED' order by ps.suggestId", PlanSuggestion.class)
					.setParameter("ids", subjectOf.keySet())
					.getResultList();
			for (PlanSuggestion ps : offered) {
				if (addCandidates.size() >= MAX_ADD_CANDIDATES) break;
				String code = subjectOf.get(ps.getSubjectPlan().getSubjectPlanId());
				String seedId = "s" + ps.getSuggestId();
				List<String> facts = new ArrayList<>();
				facts.add(SUBJECT_NAME.get(code) + " 제안: " + ps.getTitle());
				if (ps.getReason() != null && !ps.getReason().isBlank()) facts.add("제안 이유: " + ps.getReason());
				facts.add(SUBJECT_NAME.get(code) + " 지난주 체크 " + rateOf.get(code) + "%");
				Map<String, Object> c = new LinkedHashMap<>();
				c.put("seedId", seedId);
				c.put("subject", SUBJECT_NAME.get(code));
				c.put("topic", ps.getTitle());
				c.put("facts", facts);
				addCandidates.add(c);
				addInfo.put(seedId, new Object[] { ps, code });
			}
		}

		// 6) 파이썬 호출 (실패하면 비율 그대로, 넣기·빼기 없이)
		Map<String, Object> py = new LinkedHashMap<>();
		py.put("planType", type);
		py.put("weekNo", ChronoUnit.WEEKS.between(mondayOf(plan.getStartDate()), monday) + 1);
		py.put("lastWeek", md(lastMon) + "~" + md(lastSun));
		List<Map<String, Object>> pySubjects = new ArrayList<>();
		for (String code : codes) {
			Map<String, Object> s = new LinkedHashMap<>();
			s.put("name", SUBJECT_NAME.get(code));
			s.put("checkRate", rateOf.get(code));
			s.put("items", itemsOf.getOrDefault(code, List.of()));
			pySubjects.add(s);
		}
		py.put("subjects", pySubjects);
		py.put("weakness", List.of());          // 정시 약점 순위 변화는 아직 저장된 기록이 없어 비운다 (프롬프트는 이때 진도 꼴로 쓴다)
		py.put("examRange", examRange);
		Map<String, Integer> ratioByName = new LinkedHashMap<>();
		for (String code : codes) ratioByName.put(SUBJECT_NAME.get(code), ratioNow.get(code));
		py.put("ratioNow", ratioByName);
		py.put("minPct", minPct);
		py.put("maxPct", maxPct);
		py.put("droppable", droppable);
		py.put("addCandidates", addCandidates);
		py.put("offerCandidates", List.of());   // 새 제안 재료(약점·족보)는 아직 만드는 곳이 없어 비운다

		Map<String, Object> res;
		boolean fallback;
		try {
			res = pythonClient.post(PlanAiFeature.WEEKCHECK, "/weekCheck", py);
			fallback = Boolean.TRUE.equals(res.get("fallback"));
		} catch (Exception e) {
			e.printStackTrace();
			res = new HashMap<>();
			fallback = true;
		}

		// 7) 결과와 제안 정리. 과목 이름은 코드로 되돌린다
		Map<String, String> codeByName = new HashMap<>();
		for (String code : codes) codeByName.put(SUBJECT_NAME.get(code), code);

		List<Map<String, Object>> changes = new ArrayList<>();
		if (res.get("changes") instanceof List) {
			for (Object o : (List<?>) res.get("changes")) {
				if (!(o instanceof Map)) continue;
				Map<?, ?> c = (Map<?, ?>) o;
				String code = codeByName.get(String.valueOf(c.get("subject")));
				if (code == null) continue;
				Map<String, Object> one = new LinkedHashMap<>();
				one.put("subject", code);
				one.put("text", c.get("text"));
				one.put("state", c.get("state"));
				changes.add(one);
			}
		}

		List<Map<String, Object>> proposals = new ArrayList<>();
		// RATIO: 이유가 있고 실제로 바뀐 과목이 있을 때만
		if (res.get("pct") instanceof Map) {
			Map<?, ?> pctRes = (Map<?, ?>) res.get("pct");
			Object why = pctRes.get("why");
			if (why != null && pctRes.get("to") instanceof Map) {
				Map<String, Integer> to = new LinkedHashMap<>();
				for (Map.Entry<?, ?> e : ((Map<?, ?>) pctRes.get("to")).entrySet()) {
					String code = codeByName.get(String.valueOf(e.getKey()));
					if (code != null && e.getValue() instanceof Number) to.put(code, ((Number) e.getValue()).intValue());
				}
				if (to.keySet().equals(ratioNow.keySet()) && to.values().stream().mapToInt(Integer::intValue).sum() == 100 && !to.equals(ratioNow)) {
					Map<String, Object> p = new LinkedHashMap<>();
					p.put("id", "RATIO");
					p.put("from", ratioNow);
					p.put("to", to);
					p.put("why", why);
					proposals.add(p);
				}
			}
		}
		// ADD: 넣을 날은 코드가 정한다 (이번 주 남는 시간이 가장 많은 날, 30분)
		if (res.get("add") instanceof Map) {
			Map<?, ?> add = (Map<?, ?>) res.get("add");
			Object[] info = addInfo.get(String.valueOf(add.get("seedId")));
			if (info != null) {
				PlanSuggestion ps = (PlanSuggestion) info[0];
				LocalDate day = roomiest(spareOf(plan, openDays(plan, today, monday), all));
				if (day != null) {
					Map<String, Object> p = new LinkedHashMap<>();
					p.put("id", "ADD");
					p.put("suggestId", ps.getSuggestId());
					p.put("subject", info[1]);
					p.put("title", ps.getTitle());
					p.put("date", day.toString());
					p.put("minutes", SUGGEST_MINUTES);
					p.put("why", add.get("why"));
					proposals.add(p);
				}
			}
		}
		// DROP
		if (res.get("drop") instanceof Map) {
			Map<?, ?> drop = (Map<?, ?>) res.get("drop");
			Object[] info = dropInfo.get(String.valueOf(drop.get("taskId")));
			if (info != null) {
				PlanSuggestion ps = (PlanSuggestion) info[0];
				Map<String, Object> p = new LinkedHashMap<>();
				p.put("id", "DROP");
				p.put("suggestId", ps.getSuggestId());
				p.put("subject", info[2]);
				p.put("title", ps.getTitle());
				p.put("studyIds", info[1]);
				p.put("why", drop.get("why"));
				proposals.add(p);
			}
		}
		// CARRY: 지난주에 안 한 할 일 (AI가 정하지 않음)
		List<Long> undone = new ArrayList<>();
		for (Study s : last) if (!s.getChecked()) undone.add(s.getStudyId());
		if (!undone.isEmpty()) {
			// 미리 계산해 하루에 얼마나 더 하는지 알려 준다. 실제 날짜는 적용할 때 다시 계산한다 (비율·넣기·빼기를 함께 고르면 조금 달라진다)
			CarryPlanner.Result preview = planCarry(plan, today, all, new HashSet<>(undone));
			if (undone.stream().anyMatch(preview.moved::containsKey)) {
				Map<String, Object> p = new LinkedHashMap<>();
				p.put("id", "CARRY");
				p.put("studyIds", undone);
				p.put("count", undone.size());
				p.put("why", preview.leftover.isEmpty()
						? "하루에 " + preview.extra + "분쯤 더 하면 " + md(preview.until) + "까지 따라잡아요. 뒤에 있던 할 일은 조금씩 밀려요"
						: "하루에 최대 " + preview.extra + "분 더 해도 " + preview.leftover.size() + "개는 넣을 자리가 없어요. 앞에서부터 넣을 수 있는 만큼만 넣어요");
				proposals.add(p);
			}
		}

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("planType", type);
		result.put("weekNo", py.get("weekNo"));
		result.put("lastWeekStart", lastMon.toString());
		result.put("lastWeekEnd", lastSun.toString());
		result.put("stats", stats);
		result.put("subjectRates", subjectRates);
		result.put("changes", changes);
		result.put("fallback", fallback);

		PlanWeekCheck check = PlanWeekCheck.builder()
				.plan(plan)
				.weekStart(monday)
				.result(json(result))
				.proposals(json(proposals))
				.status("PENDING")
				.build();
		return planWeekCheckRepository.save(check);
	}

	/** 저장된 점검을 화면 모양으로 */
	private Map<String, Object> view(Plan plan, PlanWeekCheck check, LocalDate today) {
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("available", true);
		out.put("checkId", check.getCheckId());
		out.put("status", check.getStatus());
		out.put("canApply", "PENDING".equals(check.getStatus()) && check.getWeekStart().equals(mondayOf(today)));
		out.put("weekStart", check.getWeekStart());
		out.put("weekEnd", check.getWeekStart().plusDays(6));
		LocalDate next = check.getWeekStart().plusDays(7);
		out.put("nextCheckDate", next.isAfter(plan.getEndDate()) ? null : next);
		out.putAll(parse(check.getResult(), new TypeReference<Map<String, Object>>() {}, Map.of()));
		out.put("proposals", parse(check.getProposals(), new TypeReference<List<Map<String, Object>>>() {}, List.of()));
		out.put("appliedIds", parse(check.getAppliedIds(), new TypeReference<List<String>>() {}, List.of()));
		out.put("appliedAt", check.getAppliedAt());
		return out;
	}

	// ───────────────────────── 적용하기 / 그대로 두기 ─────────────────────────

	/** 로그인한 사람의 진행 중 플랜(type)의, 이번 주 PENDING 점검만 */
	private PlanWeekCheck pendingCheck(Plan plan, Long checkId, LocalDate today) {
		PlanWeekCheck check = planWeekCheckRepository.findById(checkId)
				.orElseThrow(() -> new IllegalArgumentException("점검이 없습니다: " + checkId));
		if (!check.getPlan().getPlanId().equals(plan.getPlanId())) throw new IllegalArgumentException("이 플랜의 점검이 아닙니다: " + checkId);
		if (!"PENDING".equals(check.getStatus())) throw new IllegalStateException("이미 끝난 점검입니다");
		if (!check.getWeekStart().equals(mondayOf(today))) throw new IllegalStateException("지난 주 점검은 적용할 수 없습니다");
		return check;
	}

	@Override
	public Map<String, Object> apply(Long memberId, String type, Long checkId, List<String> ids) throws Exception {
		checkType(type);
		Long planId = activePlan(memberId, type).getPlanId();
		Set<String> chosen = new HashSet<>(ids == null ? List.of() : ids);
		Object lock = LOCKS.computeIfAbsent(planId, k -> new Object());
		synchronized (lock) {
			return inTx(() -> applyInTx(planId, checkId, chosen));
		}
	}

	private Map<String, Object> applyInTx(Long planId, Long checkId, Set<String> chosen) {
		LocalDate today = today();
		LocalDate monday = mondayOf(today);
		Plan plan = em.find(Plan.class, planId);
		PlanWeekCheck check = pendingCheck(plan, checkId, today);
		Map<Long, String> subjectOf = subjectOf(plan);
		List<Map<String, Object>> proposals = new ArrayList<>(parse(check.getProposals(), new TypeReference<List<Map<String, Object>>>() {}, List.of()));
		// 적용 순서 고정: 비율(남은 할 일 시간 조정) → 빼기 → 넣기 → 옮기기. 옮긴 할 일은 비율로 다시 늘이거나 줄이지 않고, 옮길 날짜는 넣고 뺀 뒤에 계산한다
		proposals.sort(Comparator.comparingInt((Map<String, Object> p) -> APPLY_ORDER.indexOf(String.valueOf(p.get("id")))));

		List<String> applied = new ArrayList<>();
		List<String> notes = new ArrayList<>();
		int carried = 0, notCarried = 0;
		int extra = 0;   // 옮기기가 하루에 더 쓸 수 있는 분 (이만큼은 넘김 안내에서 뺀다)

		for (Map<String, Object> p : proposals) {
			String id = String.valueOf(p.get("id"));
			if (!chosen.contains(id)) continue;

			if ("RATIO".equals(id)) {
				// 비율 저장 + 오늘부터 남은 교재·범위 할 일의 시간을 새 비율/지금 비율로 늘이거나 줄인다 (5분 단위, 최소 5분)
				Map<String, Integer> from = OM.convertValue(p.get("from"), new TypeReference<Map<String, Integer>>() {});
				Map<String, Integer> to = OM.convertValue(p.get("to"), new TypeReference<Map<String, Integer>>() {});
				plan.setRatioPct(json(to));
				for (Study s : activeStudies(planId)) {
					if (s.getChecked() || s.getStudyDate().isBefore(today) || isSuggest(s) || isUser(s)) continue;
					String code = codeOf(s, subjectOf);
					Integer f = from.get(code), t = to.get(code);
					if (f == null || t == null || f <= 0 || f.equals(t)) continue;
					int minutes = (int) (Math.round(s.getEstMinutes() * (double) t / f / 5.0) * 5);
					s.setEstMinutes(Math.max(MIN_MINUTES, minutes));
				}
				applied.add(id);

			} else if ("ADD".equals(id)) {
				PlanSuggestion ps = em.find(PlanSuggestion.class, ((Number) p.get("suggestId")).longValue());
				if (ps == null || !"OFFERED".equals(ps.getStatus())) {
					notes.add("넣으려던 제안이 이미 플랜에 있어요");
					continue;
				}
				int minutes = ((Number) p.get("minutes")).intValue();
				LocalDate day = LocalDate.parse(String.valueOf(p.get("date")));
				if (day.isBefore(today)) {                 // 점검을 연 뒤 날짜가 지났으면 다시 고른다
					day = roomiest(spareOf(plan, openDays(plan, today, monday), activeStudies(planId)));
					if (day == null) {
						notes.add("이번 주에 제안을 넣을 날이 없어요");
						continue;
					}
				}
				SubjectPlan sp = ps.getSubjectPlan();
				em.persist(Study.builder()
						.studyGroupId(ps.getSuggestId())   // 플랜 만들기와 같이 제안 id로 묶는다
						.plan(plan)
						.subjectPlan(sp)
						.category("SUGGEST")
						.title(ps.getTitle())
						.studyDate(day)
						.estMinutes(minutes)
						.sourceSuggest(ps)
						.reason(ps.getReason())
						.reasonTags(json(List.of("주간 점검")))
						.steps(ps.getSteps())
						.build());
				ps.setStatus("ADDED");
				ps.setStartDate(day);
				ps.setEndDate(day);
				ps.setEstMinutes(minutes);
				applied.add(id);

			} else if ("DROP".equals(id)) {
				// 오늘 이후의 안 한 제안 할 일만 지운다(is_active=false). 제안은 제안 칸으로 돌아간다(OFFERED)
				Long suggestId = ((Number) p.get("suggestId")).longValue();
				PlanSuggestion ps = em.find(PlanSuggestion.class, suggestId);
				List<Study> list = em.createQuery("select s from Study s where s.plan.planId = :p and s.sourceSuggest.suggestId = :sg and s.isActive = true", Study.class)
						.setParameter("p", planId).setParameter("sg", suggestId).getResultList();
				for (Study s : list) {
					if (!s.getChecked() && !s.getStudyDate().isBefore(today)) s.setIsActive(false);
				}
				if (ps != null) {
					ps.setStatus("OFFERED");
					ps.setStartDate(null);
					ps.setEndDate(null);
					ps.setEstMinutes(null);
				}
				applied.add(id);

			} else if ("CARRY".equals(id)) {
				em.flush();   // 위에서 넣고 뺀 할 일까지 반영해 날짜를 계산한다
				List<Study> active = activeStudies(planId);
				Set<Long> saved = new HashSet<>();
				for (Object o : (List<?>) p.get("studyIds")) saved.add(((Number) o).longValue());
				LocalDate lastMon = monday.minusDays(7);
				Set<Long> want = new HashSet<>();
				for (Study s : active) {
					// 그새 체크했거나 날짜를 옮긴 할 일은 건드리지 않는다
					if (!saved.contains(s.getStudyId()) || s.getChecked()) continue;
					if (s.getStudyDate().isBefore(lastMon) || !s.getStudyDate().isBefore(monday)) continue;
					want.add(s.getStudyId());
				}
				if (!want.isEmpty()) {
					CarryPlanner.Result moved = planCarry(plan, today, active, want);
					for (Study s : active) {
						LocalDate day = moved.moved.get(s.getStudyId());
						if (day == null) continue;
						s.setStudyDate(day);
						if (want.contains(s.getStudyId())) carried++;
					}
					notCarried = want.size() - carried;
					extra = CarryPlanner.MAX_EXTRA;
					if (moved.leftover.isEmpty()) {
						notes.add("하루에 " + moved.extra + "분쯤 더 하면 " + md(moved.until) + "까지 따라잡아요");
					}
					if (notCarried > 0) notes.add("넣을 자리가 없어 " + notCarried + "개는 지난주에 그대로 뒀어요");
				}
				applied.add(id);
			}
		}

		// 하루 공부 시간을 넘긴 날 (넣기·옮기기 뒤)
		em.flush();
		List<String> over = overDays(spareOf(plan, openDays(plan, today, monday), activeStudies(planId)), extra);
		if (!over.isEmpty() && (applied.contains("ADD") || applied.contains("CARRY"))) {
			notes.add("하루 공부 시간을 넘긴 날이 있어요: " + String.join(", ", over));
		}

		check.setStatus("APPLIED");
		check.setAppliedIds(json(applied));
		check.setAppliedAt(LocalDateTime.now());

		Map<String, Object> out = new LinkedHashMap<>();
		out.put("status", check.getStatus());
		out.put("appliedIds", applied);
		out.put("carried", carried);
		out.put("notCarried", notCarried);
		out.put("notes", notes);
		return out;
	}

	@Override
	public Map<String, Object> keep(Long memberId, String type, Long checkId) throws Exception {
		checkType(type);
		Long planId = activePlan(memberId, type).getPlanId();
		Object lock = LOCKS.computeIfAbsent(planId, k -> new Object());
		synchronized (lock) {
			return inTx(() -> {
				Plan plan = em.find(Plan.class, planId);
				PlanWeekCheck check = pendingCheck(plan, checkId, today());
				check.setStatus("KEPT");
				check.setAppliedIds(json(List.of()));
				check.setAppliedAt(LocalDateTime.now());
				Map<String, Object> out = new LinkedHashMap<>();
				out.put("status", check.getStatus());
				out.put("appliedIds", List.of());
				return out;
			});
		}
	}
}
