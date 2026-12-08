package com.nabi.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.ExamSchedule;
import com.nabi.entity.Member;
import com.nabi.entity.Plan;
import com.nabi.entity.PlanSuggestion;
import com.nabi.entity.Study;
import com.nabi.entity.Subject;
import com.nabi.entity.SubjectLearningItem;
import com.nabi.entity.SubjectPlan;
import com.nabi.repository.PlanMakeQueryRepository;
import com.nabi.repository.PlanRepository;
import com.nabi.repository.PlanSuggestionRepository;
import com.nabi.repository.StudyRepository;
import com.nabi.repository.SubjectLearningItemRepository;
import com.nabi.repository.SubjectPlanRepository;
import com.nabi.util.PythonClient;

@Service
public class PlanMakeServiceImpl implements PlanMakeService {

	@Autowired
	private PlanMakeQueryRepository planMakeQueryRepository;
	
	@Autowired
	private PythonClient pythonClient;
	
	@Autowired
	private PlanRepository planRepository;
 
	@Autowired
	private SubjectPlanRepository subjectPlanRepository;
 
	@Autowired
	private SubjectLearningItemRepository subjectLearningItemRepository;
 
	@Autowired
	private PlanSuggestionRepository planSuggestionRepository;
 
	@Autowired
	private StudyRepository studyRepository;
 
	private static final ObjectMapper OM = new ObjectMapper();
 
	private static String json(Object o) throws Exception {
		return o == null ? null : OM.writeValueAsString(o);
	}
	
	@Override
	public List<Map<String, Object>> getExamList(Long id) throws Exception {
		return planMakeQueryRepository.findExamSubjectScheduleList(id);
	}

	@Override
	public Map<String, Object> fill(Map<String, Object> data) throws Exception {
	    Map<String, Object> body = new HashMap<>();
	    body.put("planType", data.get("planType"));
	    body.put("subjects", List.of("KOR", "ENG", "MATH"));
	    body.put("fallbackSubject", data.get("fallbackSubject"));
	    body.put("text", data.get("text"));
	    
	    List<String> selected = (List<String>) data.get("selectedSubjects");


	    Map<String, Object> result = pythonClient.post("/fill", body);

	    List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("rows");
	    
	    List<Map<String, Object>> kept = new ArrayList<>();
	    Set<String> skipped = new LinkedHashSet<>();

	    for (Map<String, Object> row : rows) {
	        String subject = (String) row.get("subject");
	        if (selected.contains(subject)) kept.add(row);
	        else skipped.add(subject);
	    }

	    result.put("rows", kept);
	    result.put("skippedSubjects", new ArrayList<>(skipped));
	    return result;
	}

	@Override
	public Map<String, Object> toc(List<MultipartFile> photos, String subject, String bookTitle, String bookType)
			throws Exception {
	    // 1) 검사: photos가 비었으면 막기, 타입이 jpeg/png가 아니면 막기
		if (photos == null || photos.isEmpty()) {
		    throw new IllegalArgumentException("사진이 없어요");
		}
		if (photos.size() > 10) {
		    throw new IllegalArgumentException("사진은 한 번에 10장까지 올릴 수 있어요");
		}
		for (MultipartFile p : photos) {
		    String type = p.getContentType();
		    if (p.isEmpty()) {
		        throw new IllegalArgumentException("빈 파일이 있어요");
		    }
		    if (!"image/jpeg".equals(type) && !"image/png".equals(type)) {
		        throw new IllegalArgumentException("JPG나 PNG 사진만 올릴 수 있어요");
		    }
		}
	    // 2) 사진마다 base64로 바꿔서 리스트로 만들기
	    List<Map<String, String>> photoList = new ArrayList<>();
	    for (MultipartFile p : photos) {
	        Map<String, String> item = new HashMap<>();
	        item.put("photoBase64", Base64.getEncoder().encodeToString(p.getBytes()));
	        item.put("mediaType", p.getContentType());
	        photoList.add(item);
	    }

	    // 3) 파이썬에 보낼 본문
	    Map<String, Object> body = new HashMap<>();
	    body.put("bookTitle", bookTitle);
	    body.put("bookType", bookType);
	    body.put("subject", subject);
	    body.put("photos", photoList);

	    // 4) 호출하고 5) 결과를 그대로 반환 (fill 때와 같은 방식)
	    return pythonClient.post("/TocPhoto", body);
	}

	@Override
	public Map<String, Object> interpret(Map<String, Object> body) throws Exception {
		 final Set<String> subjectCodes = Set.of("KOR", "ENG", "MATH");
		    final int maxRows = 30;      // 한 과목 교재 줄 상한
		    final int maxWish = 2000;    // 바라는 점 글자 상한

		    Object raw = body.get("subjects");
		    if (!(raw instanceof List) || ((List<?>) raw).isEmpty()) {
		        throw new IllegalArgumentException("과목이 없습니다");
		    }

		    List<Map<String, Object>> subjects = new ArrayList<>();
		    Set<String> seen = new HashSet<>();
		    for (Object o : (List<?>) raw) {
		        Map<String, Object> s = (Map<String, Object>) o;
		        String code = String.valueOf(s.get("subject"));
		        if (!subjectCodes.contains(code) || !seen.add(code)) {
		            throw new IllegalArgumentException("과목 코드가 올바르지 않습니다: " + code);
		        }

		        List<Object> rows = s.get("rows") instanceof List ? (List<Object>) s.get("rows") : new ArrayList<>();
		        if (rows.size() > maxRows) {
		            throw new IllegalArgumentException("교재 줄이 너무 많습니다");
		        }
		        String wish = s.get("wish") == null ? "" : String.valueOf(s.get("wish"));
		        if (wish.length() > maxWish) {
		            throw new IllegalArgumentException("바라는 점이 너무 깁니다");
		        }

		        // 파이썬이 쓰는 키만 골라서 보낸다 (목차 toc 같은 건 여기서 걸러진다)
		        Map<String, Object> one = new HashMap<>();
		        one.put("subject", code);
		        one.put("examDate", s.get("examDate"));
		        one.put("rows", rows);
		        one.put("wish", wish);
		        subjects.add(one);
		    }

		    Map<String, Object> py = new HashMap<>();
		    py.put("planType", "NAESIN");
		    py.put("today", body.get("today"));
		    py.put("planStart", body.get("planStart"));
		    py.put("planEnd", body.get("planEnd"));
		    py.put("subjects", subjects);

		    // ↓ fill 에서 파이썬을 부르는 줄을 그대로 복사하고 경로만 "/interpret" 로 바꾼다.
		    //    (예: return pythonClient.post("/interpret", py);)
		    return pythonClient.post("/interpret", py);
	}

	@Override
	public Map<String, Object> ratio(Map<String, Object> body) throws Exception {
		List<Map<String, Object>> subjects = (List<Map<String, Object>>) body.get("subjects");
	    int n = (subjects == null) ? 0 : subjects.size();
	    if (n < 2 || n > 3) throw new IllegalArgumentException("과목은 2~3개만 가능해요");

	    int min = (n == 3) ? 15 : 20;
	    int max = (n == 3) ? 50 : 60;

	    Map<String, Object> payload = new HashMap<>(body);   // 프런트 값 복사 후 서버 값 덮어쓰기
	    payload.put("minPct", min);
	    payload.put("maxPct", max);
	    payload.put("pinned", List.of());
	    payload.put("wishes", List.of());
	    payload.put("weeklyMinutes", null);

        try {
            Map<String, Object> res = pythonClient.post("/ratio", payload);   // ← interpret의 호출부 참고
            validateRatio(res, subjects, min, max);
            return res;
        } catch (Exception e) {
        	e.printStackTrace();
        	throw new IllegalStateException("비율 제안 실패", e);
        }
	    
	}
	
	private void validateRatio(Map<String, Object> res, List<Map<String, Object>> subjects, int min, int max) {
	    List<Map<String, Object>> ratios = (List<Map<String, Object>>) res.get("ratios");
	    if (ratios == null || ratios.size() != subjects.size()) throw new IllegalStateException("ratios 개수 불일치");

	    Set<String> expected = subjects.stream().map(s -> (String) s.get("subject")).collect(Collectors.toSet());
	    Set<String> actual = ratios.stream().map(r -> (String) r.get("subject")).collect(Collectors.toSet());
	    if (!expected.equals(actual)) throw new IllegalStateException("과목 불일치");

	    int sum = 0;
	    for (Map<String, Object> r : ratios) {
	        int pct = ((Number) r.get("pct")).intValue();    // JSON 숫자는 Integer/Double로 올 수 있어 Number로 받음
	        if (pct % 5 != 0 || pct < min || pct > max) throw new IllegalStateException("pct 위반: " + pct);
	        String why = (String) r.get("why");
	        if (why != null && why.length() > 50) throw new IllegalStateException("why 길이 초과");
	        sum += pct;
	    }
	    if (sum != 100) throw new IllegalStateException("합계 " + sum);
	}

	private static final List<String> PLAN_ITEM_KEYS = List.of(
			"itemKey", "itemType", "name", "scopeText", "progressText",
			"targetEndDate", "lectureDays", "lectureMinutes", "note");

	@Override
	public Map<String, Object> plan(Map<String, Object> body) throws Exception {
		final Set<String> subjectCodes = Set.of("KOR", "ENG", "MATH");
		final int maxItems = 30;     // 한 과목 항목 상한
		final int maxWish = 2000;    // 바라는 점 글자 상한

		String subject = String.valueOf(body.get("subject"));
		if (!subjectCodes.contains(subject)) {
			throw new IllegalArgumentException("과목 코드가 올바르지 않습니다: " + subject);
		}

		// 1) 기간: 시작은 오늘과 플랜 시작일 중 늦은 날, 끝은 시험일이 있으면 시험일 전날 (플랜 끝을 넘지 않게)
		LocalDate today = LocalDate.parse(String.valueOf(body.get("today")));
		LocalDate planStart = LocalDate.parse(String.valueOf(body.get("planStart")));
		LocalDate end = LocalDate.parse(String.valueOf(body.get("planEnd")));
		LocalDate start = planStart.isAfter(today) ? planStart : today;

		Object examRaw = body.get("examDate");
		LocalDate exam = (examRaw == null || String.valueOf(examRaw).isBlank()) ? null : LocalDate.parse(String.valueOf(examRaw));
		if (exam != null && exam.minusDays(1).isBefore(end)) {
			end = exam.minusDays(1);
		}
		if (end.isBefore(start)) {
			throw new IllegalArgumentException("플랜 기간이 없습니다: " + subject);
		}
		String planBasis = (exam != null) ? "EXAM_RANGE" : "TEXTBOOK_PROGRESS";

		// 2) 항목: 파이썬이 쓰는 키만 골라서 보낸다
		List<Map<String, Object>> items = new ArrayList<>();
		Set<String> keys = new HashSet<>();
		if (body.get("items") instanceof List) {
			for (Object o : (List<?>) body.get("items")) {
				if (!(o instanceof Map)) continue;
				Map<?, ?> it = (Map<?, ?>) o;
				String key = it.get("itemKey") == null ? "" : String.valueOf(it.get("itemKey"));
				if (key.isBlank() || !keys.add(key)) {
					throw new IllegalArgumentException("itemKey가 비었거나 겹칩니다");
				}
				Map<String, Object> one = new HashMap<>();
				for (String k : PLAN_ITEM_KEYS) one.put(k, it.get(k));
				items.add(one);
			}
		}
		if (items.size() > maxItems) {
			throw new IllegalArgumentException("항목이 너무 많습니다");
		}

		String wish = body.get("wish") == null ? "" : String.valueOf(body.get("wish")).trim();
		if (wish.length() > maxWish) {
			throw new IllegalArgumentException("바라는 점이 너무 깁니다");
		}
		// 다시 만들기: 학생이 적은 수정 방향을 바라는 점에 덧붙인다
		String feedback = body.get("feedback") == null ? "" : String.valueOf(body.get("feedback")).trim();
		if (feedback.length() > 300) {
			throw new IllegalArgumentException("수정 방향이 너무 깁니다");
		}
		int weeklyMinutes = body.get("weeklyMinutes") instanceof Number ? ((Number) body.get("weeklyMinutes")).intValue() : 0;
		int ratioPct = body.get("ratioPct") instanceof Number ? ((Number) body.get("ratioPct")).intValue() : 0;
		if (weeklyMinutes < 0 || ratioPct < 0 || ratioPct > 100) {
			throw new IllegalArgumentException("시간이나 비율 값이 올바르지 않습니다");
		}

		// 3) 구간은 코드가 정한다
		List<Map<String, Object>> sections = buildPlanSections(start, end);

		Map<String, Object> result;
		if (items.isEmpty()) {
			// 항목이 없는 과목은 AI를 부르지 않는다. 구간만 빈 배정으로 돌려준다
			List<Map<String, Object>> empty = new ArrayList<>();
			for (Map<String, Object> s : sections) {
				Map<String, Object> e = new HashMap<>(s);
				e.put("goal", null);
				e.put("allocations", new ArrayList<>());
				e.put("learningSummary", "");
				empty.add(e);
			}
			result = new HashMap<>();
			result.put("subject", subject);
			result.put("planBasis", planBasis);
			result.put("aiSummary", null);
			result.put("sections", empty);
			result.put("wishNotes", new ArrayList<>());
			result.put("feedbackNotes", new ArrayList<>());
			result.put("empty", true);
		} else {
			Map<String, Object> py = new HashMap<>();
			py.put("today", today.toString());
			py.put("planStart", start.toString());
			py.put("planEnd", end.toString());
			py.put("subject", subject);
			py.put("planBasis", planBasis);
			py.put("examDate", exam == null ? null : exam.toString());
			py.put("sections", sections);
			py.put("items", items);
			py.put("memos", List.of());                  // 메모 입력 칸이 아직 없다
			py.put("weeklyMinutes", weeklyMinutes);
			py.put("ratioPct", ratioPct);
			List<String> wishes = new ArrayList<>();
			if (!wish.isEmpty()) wishes.add(wish);
			py.put("wishes", wishes);
			py.put("feedback", feedback.isEmpty() ? null : feedback);   // 수정 방향은 바라는 점과 따로 보낸다

			result = new HashMap<>(pythonClient.post("/plan", py));   // 파이썬이 한 번 더 시도하니 여기서는 한 번만 부른다
			validatePlan(result, subject, sections);
			result.put("empty", false);
		}

		result.put("planStart", start.toString());
		result.put("planEnd", end.toString());
		result.put("examDate", exam == null ? null : exam.toString());
		result.put("weeklyMinutes", weeklyMinutes);
		result.put("ratioPct", ratioPct);
		return result;
	}

	/** 내신 구간 나누기: 월~일 주 단위, 끝의 2~3일은 시험 직전 점검(FINAL_CHECK), 일반 구간은 가능하면 2개 이상 */
	private static List<Map<String, Object>> buildPlanSections(LocalDate start, LocalDate end) {
		int n = (int) ChronoUnit.DAYS.between(start, end) + 1;
		int finalDays = Math.min(n <= 10 ? 2 : 3, n - 1);     // 하루짜리 플랜은 점검 구간 없음
		LocalDate normalEnd = end.minusDays(finalDays);

		List<LocalDate[]> chunks = new ArrayList<>();
		LocalDate cs = start;
		while (!cs.isAfter(normalEnd)) {
			LocalDate sunday = cs.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
			LocalDate ce = sunday.isAfter(normalEnd) ? normalEnd : sunday;
			chunks.add(new LocalDate[] { cs, ce });
			cs = ce.plusDays(1);
		}
		// 마지막 조각이 2일 이하면 앞 조각에 합친다
		if (chunks.size() > 1) {
			LocalDate[] last = chunks.get(chunks.size() - 1);
			if (ChronoUnit.DAYS.between(last[0], last[1]) + 1 <= 2) {
				chunks.remove(chunks.size() - 1);
				chunks.get(chunks.size() - 1)[1] = last[1];
			}
		}
		// 조각이 하나뿐이고 2일 이상이면 반으로 나눠 일반 구간을 2개로 만든다
		if (chunks.size() == 1) {
			LocalDate[] only = chunks.get(0);
			int len = (int) ChronoUnit.DAYS.between(only[0], only[1]) + 1;
			if (len >= 2) {
				LocalDate mid = only[0].plusDays((len + 1) / 2 - 1);
				chunks.set(0, new LocalDate[] { only[0], mid });
				chunks.add(new LocalDate[] { mid.plusDays(1), only[1] });
			}
		}

		List<Map<String, Object>> sections = new ArrayList<>();
		for (LocalDate[] c : chunks) {
			sections.add(planSection(sections.size() + 1, c[0], c[1], "NORMAL"));
		}
		if (finalDays > 0) {
			sections.add(planSection(sections.size() + 1, normalEnd.plusDays(1), end, "FINAL_CHECK"));
		}
		return sections;
	}

	private static Map<String, Object> planSection(int no, LocalDate s, LocalDate e, String kind) {
		Map<String, Object> m = new HashMap<>();
		m.put("sectionNo", no);
		m.put("startDate", s.toString());
		m.put("endDate", e.toString());
		m.put("kind", kind);
		return m;
	}

	private void validatePlan(Map<String, Object> res, String subject, List<Map<String, Object>> sections) {
		if (!subject.equals(res.get("subject"))) throw new IllegalStateException("과목 불일치");
		Object raw = res.get("sections");
		if (!(raw instanceof List) || ((List<?>) raw).size() != sections.size()) {
			throw new IllegalStateException("구간 개수 불일치");
		}
		List<?> got = (List<?>) raw;
		for (int i = 0; i < sections.size(); i++) {
			Map<?, ?> g = (Map<?, ?>) got.get(i);
			int no = ((Number) g.get("sectionNo")).intValue();
			if (no != ((Number) sections.get(i).get("sectionNo")).intValue()) throw new IllegalStateException("구간 번호 불일치");
			if (!sections.get(i).get("startDate").equals(g.get("startDate"))
					|| !sections.get(i).get("endDate").equals(g.get("endDate"))) {
				throw new IllegalStateException("구간 날짜가 바뀌었습니다");
			}
		}
	}
	
	private static final List<String> LABEL_ITEM_KEYS = List.of(
			"itemKey", "itemName", "itemType", "bookKind", "note");

	/** 5-A: 과목 하나의 내 학습 항목 이름을 다듬는다. 과목당 한 번 부른다 */
	@Override
	public Map<String, Object> labelItems(Map<String, Object> body) throws Exception {
		String subject = String.valueOf(body.get("subject"));
		if (!Set.of("KOR", "ENG", "MATH").contains(subject)) {
			throw new IllegalArgumentException("과목 코드가 올바르지 않습니다: " + subject);
		}

		List<Map<String, Object>> items = new ArrayList<>();
		Set<String> keys = new HashSet<>();
		if (body.get("items") instanceof List) {
			for (Object o : (List<?>) body.get("items")) {
				if (!(o instanceof Map)) continue;
				Map<?, ?> it = (Map<?, ?>) o;
				String key = it.get("itemKey") == null ? "" : String.valueOf(it.get("itemKey"));
				if (key.isBlank() || !keys.add(key)) {
					throw new IllegalArgumentException("itemKey가 비었거나 겹칩니다");
				}
				Map<String, Object> one = new HashMap<>();
				for (String k : LABEL_ITEM_KEYS) one.put(k, it.get(k));
				items.add(one);
			}
		}
		if (items.size() > 30) {
			throw new IllegalArgumentException("항목이 너무 많습니다");
		}

		if (items.isEmpty()) {                 // 항목이 없으면 AI를 부르지 않는다
			Map<String, Object> empty = new HashMap<>();
			empty.put("subject", subject);
			empty.put("items", new ArrayList<>());
			empty.put("fallback", false);
			return empty;
		}

		Map<String, Object> py = new HashMap<>();
		py.put("planType", "NAESIN");
		py.put("subject", subject);
		py.put("items", items);

		Map<String, Object> res = pythonClient.post("/label", py);   // 실패해도 파이썬이 대체값을 주므로 한 번만 부른다
		validateLabel(res, items);
		return res;
	}

	private void validateLabel(Map<String, Object> res, List<Map<String, Object>> items) {
		Object raw = res.get("items");
		if (!(raw instanceof List) || ((List<?>) raw).size() != items.size()) {
			throw new IllegalStateException("항목 개수 불일치");
		}
		List<?> got = (List<?>) raw;
		for (int i = 0; i < items.size(); i++) {
			Map<?, ?> g = (Map<?, ?>) got.get(i);
			if (!items.get(i).get("itemKey").equals(g.get("itemKey"))) {
				throw new IllegalStateException("itemKey 순서 불일치");
			}
			Object label = g.get("label");
			if (!(label instanceof String) || ((String) label).isBlank()) {
				throw new IllegalStateException("label이 비었습니다");
			}
		}
	}
	
	private static final Map<String, String> SUBJECT_NAME = Map.of("KOR", "국어", "ENG", "영어", "MATH", "수학");

	private static String text(Object o) {
		return o == null ? "" : String.valueOf(o).trim();
	}

	/** "1~3단원"은 3, "p.20~80"은 61처럼 분량을 센다. 숫자가 없으면 0 */
	private static int scopeAmount(String scope) {
		int sum = 0;
		Matcher m = Pattern.compile("(\\d+)\\s*(?:[~\\-]\\s*(\\d+))?").matcher(scope);
		while (m.find()) {
			int from = Integer.parseInt(m.group(1));
			int to = m.group(2) == null ? from : Integer.parseInt(m.group(2));
			sum += Math.abs(to - from) + 1;
		}
		return sum;
	}

	/** 단원, 쪽, 회, 강은 단위가 달라서 서로 비교하지 않는다. 묶음을 나누는 기준 */
	private static String scopeUnit(String scope) {
		if (scope.contains("단원")) return "단원";
		if (scope.contains("쪽") || scope.toLowerCase().contains("p.")) return "쪽";
		if (scope.contains("회")) return "회";
		if (scope.contains("강")) return "강";
		return "기타";
	}

	/** 제안 재료로 쓸 항목 1개: 항목이 가장 많은 단위 묶음에서 분량이 가장 큰 RANGE, 없으면 첫 RANGE, 그것도 없으면 첫 BOOK */
	private static Map<String, Object> pickSeedItem(List<Map<String, Object>> items) {
		Map<String, List<Map<String, Object>>> byUnit = new LinkedHashMap<>();
		Map<String, Object> firstRange = null, firstBook = null;
		for (Map<String, Object> it : items) {
			String type = text(it.get("itemType"));
			String scope = text(it.get("scopeText"));
			if ("RANGE".equals(type) && !scope.isEmpty()) {
				if (firstRange == null) firstRange = it;
				if (scopeAmount(scope) > 0) byUnit.computeIfAbsent(scopeUnit(scope), k -> new ArrayList<>()).add(it);
			} else if ("BOOK".equals(type) && firstBook == null) {
				firstBook = it;
			}
		}
		List<Map<String, Object>> best = null;
		for (List<Map<String, Object>> g : byUnit.values()) {
			if (best == null || g.size() > best.size()) best = g;
		}
		if (best != null) {
			Map<String, Object> pick = best.get(0);
			for (Map<String, Object> it : best) {
				if (scopeAmount(text(it.get("scopeText"))) > scopeAmount(text(pick.get("scopeText")))) pick = it;
			}
			return pick;
		}
		return firstRange != null ? firstRange : firstBook;
	}

	/** 6번: 과목마다 제안 재료 하나를 골라 파이썬에 한 번에 보낸다 (내신은 "범위 제안"만) */
	@Override
	public Map<String, Object> suggest(Map<String, Object> body) throws Exception {
		LocalDate today = LocalDate.parse(String.valueOf(body.get("today")));
		if (!(body.get("subjects") instanceof List)) {
			throw new IllegalArgumentException("과목이 없습니다");
		}

		List<Map<String, Object>> seeds = new ArrayList<>();
		Map<String, Map<String, Object>> info = new HashMap<>();   // seedId → 제목을 만들 재료
		Set<String> seen = new HashSet<>();
		for (Object o : (List<?>) body.get("subjects")) {
			if (!(o instanceof Map)) continue;
			Map<?, ?> s = (Map<?, ?>) o;
			String code = String.valueOf(s.get("subject"));
			if (!SUBJECT_NAME.containsKey(code) || !seen.add(code)) {
				throw new IllegalArgumentException("과목 코드가 올바르지 않습니다: " + code);
			}
			if (!(s.get("items") instanceof List)) continue;

			List<Map<String, Object>> items = new ArrayList<>();
			for (Object x : (List<?>) s.get("items")) {
				if (x instanceof Map) items.add((Map<String, Object>) x);
			}
			Map<String, Object> pick = pickSeedItem(items);
			if (pick == null) continue;                              // 재료가 없는 과목은 제안하지 않는다

			String name = text(pick.get("name"));
			String scope = text(pick.get("scopeText"));
			String topic = scope.isEmpty() ? name : name + " " + scope;
			boolean isRange = "RANGE".equals(text(pick.get("itemType")));

			List<String> facts = new ArrayList<>();
			List<String> tagFacts = new ArrayList<>();
			facts.add(SUBJECT_NAME.get(code) + (isRange ? " 시험 범위: " : " 교재: ") + topic);
			tagFacts.add(isRange ? "시험 범위" : "교재 진도");
			String examRaw = text(s.get("examDate"));
			if (!examRaw.isEmpty()) {
				long left = ChronoUnit.DAYS.between(today, LocalDate.parse(examRaw));
				if (left > 0) {
					facts.add("시험까지 " + left + "일 남음");
					tagFacts.add("시험 " + left + "일 전");
				}
			}

			String seedId = code + "-S";
			Map<String, Object> seed = new HashMap<>();
			seed.put("seedId", seedId);
			seed.put("subject", code);
			seed.put("topic", topic);
			seed.put("facts", facts);
			seed.put("tagFacts", tagFacts);
			seeds.add(seed);

			Map<String, Object> meta = new HashMap<>();
			meta.put("subject", code);
			meta.put("itemKey", pick.get("itemKey"));
			meta.put("topic", topic);
			info.put(seedId, meta);
		}

		Map<String, Object> result = new HashMap<>();
		if (seeds.isEmpty()) {                                       // 재료가 하나도 없으면 AI를 부르지 않는다
			result.put("suggestions", new ArrayList<>());
			result.put("fallback", false);
			return result;
		}

		Map<String, Object> py = new HashMap<>();
		py.put("planType", "NAESIN");
		py.put("suggestType", "범위 제안");
		py.put("seeds", seeds);
		Map<String, Object> res = pythonClient.post("/suggest", py);  // 실패해도 파이썬이 대체값을 주므로 한 번만 부른다

		List<?> got = validateSuggest(res, seeds);
		List<Map<String, Object>> out = new ArrayList<>();
		for (Object g : got) {
			Map<?, ?> one = (Map<?, ?>) g;
			Map<String, Object> meta = info.get(one.get("seedId"));
			Map<String, Object> row = new HashMap<>(meta);
			row.put("seedId", one.get("seedId"));
			row.put("title", meta.get("topic") + " 개념 + 점검");     // 제목은 코드가 만든다
			row.put("reason", one.get("reason"));
			row.put("tags", one.get("tags"));
			out.add(row);
		}
		result.put("suggestions", out);
		result.put("fallback", res.get("fallback"));
		return result;
	}

	private List<?> validateSuggest(Map<String, Object> res, List<Map<String, Object>> seeds) {
		Object raw = res.get("suggestions");
		if (!(raw instanceof List) || ((List<?>) raw).size() != seeds.size()) {
			throw new IllegalStateException("제안 개수 불일치");
		}
		List<?> got = (List<?>) raw;
		for (int i = 0; i < seeds.size(); i++) {
			Map<?, ?> g = (Map<?, ?>) got.get(i);
			if (!seeds.get(i).get("seedId").equals(g.get("seedId"))) {
				throw new IllegalStateException("seedId 순서 불일치");
			}
			if (text(g.get("reason")).isEmpty()) {
				throw new IllegalStateException("reason이 비었습니다");
			}
		}
		return got;
	}
	
	private static final String[] WEEKDAY_KO = { "월", "화", "수", "목", "금", "토", "일" };

	private static class PlanSubject {
		String code;
		LocalDate start, end, exam;
		int pct;
		List<Map<String, Object>> sections = new ArrayList<>();
		Map<String, Map<String, Object>> items = new LinkedHashMap<>();
	}

	private static int intOf(Object o) {
		return o instanceof Number ? ((Number) o).intValue() : 0;
	}

	private static String fmtKo(LocalDate d) {
		return d.getMonthValue() + "월 " + d.getDayOfMonth() + "일";
	}

	private static void addFact(Map<String, List<String>> facts, String kind, String fact) {
		facts.computeIfAbsent(kind, k -> new ArrayList<>()).add(fact);
	}

	/** 날짜가 속한 구간. 없으면 null */
	private static Map<String, Object> sectionOn(PlanSubject s, LocalDate day) {
		for (Map<String, Object> sec : s.sections) {
			LocalDate a = LocalDate.parse(text(sec.get("startDate")));
			LocalDate b = LocalDate.parse(text(sec.get("endDate")));
			if (!day.isBefore(a) && !day.isAfter(b)) return sec;
		}
		return null;
	}

	private static Set<String> allocKeys(Map<String, Object> sec) {
		Set<String> keys = new HashSet<>();
		if (sec.get("allocations") instanceof List) {
			for (Object a : (List<?>) sec.get("allocations")) keys.add(text(((Map<?, ?>) a).get("itemKey")));
		}
		return keys;
	}

	/** total분을 5분 단위로 weights 비율대로 나눈다. 남는 5분 덩어리는 나머지가 큰 쪽부터 하나씩 준다 */
	private static Map<String, Integer> splitByWeight(int total, Map<String, Integer> weights) {
		Map<String, Integer> out = new LinkedHashMap<>();
		for (String k : weights.keySet()) out.put(k, 0);
		int units = Math.max(total, 0) / 5;
		if (units == 0 || weights.isEmpty()) return out;

		Map<String, Long> w = new LinkedHashMap<>();
		long sum = 0;
		for (Map.Entry<String, Integer> e : weights.entrySet()) {
			long v = Math.max(e.getValue(), 0);
			w.put(e.getKey(), v);
			sum += v;
		}
		if (sum == 0) {                                   // 비율이 전부 0이면 똑같이 나눈다
			for (String k : w.keySet()) w.put(k, 1L);
			sum = w.size();
		}
		Map<String, Long> rem = new LinkedHashMap<>();
		int given = 0;
		for (Map.Entry<String, Long> e : w.entrySet()) {
			int base = (int) (units * e.getValue() / sum);
			out.put(e.getKey(), base);
			rem.put(e.getKey(), units * e.getValue() % sum);
			given += base;
		}
		for (int i = given; i < units; i++) {
			String best = null;
			for (Map.Entry<String, Long> e : rem.entrySet()) {
				if (best == null || e.getValue() > rem.get(best)) best = e.getKey();
			}
			out.put(best, out.get(best) + 1);
			rem.put(best, -1L);
		}
		for (Map.Entry<String, Integer> e : out.entrySet()) e.setValue(e.getValue() * 5);
		return out;
	}

	/**
	 * 코드 배분 1단계: 날짜별로 과목에 몇 분을 줄지 정한다 (항목별 분과 범위 조각은 다음 단계).
	 * 규칙: 쉬는 날은 가능 시간 0 / 인강은 요일에 맞춰 먼저 자리 잡기 / 아직 안 끝난 과목끼리 비율대로 /
	 *       시험 전날은 그 시험 과목만
	 */
	@Override
	public Map<String, Object> allocateDays(Map<String, Object> body) throws Exception {
		// 1) 입력 읽기
		Map<?, ?> dayMinutes = body.get("dayMinutes") instanceof Map ? (Map<?, ?>) body.get("dayMinutes") : Map.of();
		Set<String> offWeekdays = new HashSet<>();
		if (body.get("offWeekdays") instanceof List) {
			for (Object o : (List<?>) body.get("offWeekdays")) offWeekdays.add(text(o));
		}
		List<LocalDate[]> offRanges = new ArrayList<>();
		if (body.get("offRanges") instanceof List) {
			for (Object o : (List<?>) body.get("offRanges")) {
				Map<?, ?> r = (Map<?, ?>) o;
				offRanges.add(new LocalDate[] { LocalDate.parse(text(r.get("start"))), LocalDate.parse(text(r.get("end"))) });
			}
		}
		if (!(body.get("subjects") instanceof List) || ((List<?>) body.get("subjects")).isEmpty()) {
			throw new IllegalArgumentException("과목이 없습니다");
		}
		List<PlanSubject> subjects = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (Object o : (List<?>) body.get("subjects")) {
			Map<?, ?> m = (Map<?, ?>) o;
			PlanSubject s = new PlanSubject();
			s.code = text(m.get("subject"));
			if (!SUBJECT_NAME.containsKey(s.code) || !seen.add(s.code)) {
				throw new IllegalArgumentException("과목 코드가 올바르지 않습니다: " + s.code);
			}
			s.start = LocalDate.parse(text(m.get("planStart")));
			s.end = LocalDate.parse(text(m.get("planEnd")));
			s.exam = text(m.get("examDate")).isEmpty() ? null : LocalDate.parse(text(m.get("examDate")));
			s.pct = intOf(m.get("ratioPct"));
			if (m.get("sections") instanceof List) {
				for (Object x : (List<?>) m.get("sections")) s.sections.add((Map<String, Object>) x);
			}
			if (m.get("items") instanceof List) {
				for (Object x : (List<?>) m.get("items")) {
					Map<String, Object> it = (Map<String, Object>) x;
					s.items.put(text(it.get("itemKey")), it);
				}
			}
			subjects.add(s);
		}

		LocalDate first = subjects.get(0).start, last = subjects.get(0).end;
		for (PlanSubject s : subjects) {
			if (s.start.isBefore(first)) first = s.start;
			if (s.end.isAfter(last)) last = s.end;
		}

		List<Map<String, Object>> days = new ArrayList<>();
		Map<String, Integer> totals = new LinkedHashMap<>();
		for (PlanSubject s : subjects) totals.put(s.code, 0);
		Map<String, List<LocalDate>> skipped = new LinkedHashMap<>();      // "종류|인강 이름" → 건너뛴 날짜들
		Map<String, List<String>> facts = new LinkedHashMap<>();           // 종류 → 사실 문장들
		int offCount = 0;

		// 2) 날짜마다
		for (LocalDate d = first; !d.isAfter(last); d = d.plusDays(1)) {
			final LocalDate day = d;
			List<PlanSubject> active = new ArrayList<>();                   // 아직 안 끝난 과목
			for (PlanSubject s : subjects) {
				if (!day.isBefore(s.start) && !day.isAfter(s.end)) active.add(s);
			}
			if (active.isEmpty()) continue;

			String wd = WEEKDAY_KO[day.getDayOfWeek().getValue() - 1];
			boolean off = offWeekdays.contains(wd);
			for (LocalDate[] r : offRanges) {
				if (!day.isBefore(r[0]) && !day.isAfter(r[1])) off = true;
			}
			int avail = off ? 0 : intOf(dayMinutes.get(wd));
			if (off) offCount++;

			// 시험 전날이면 그 시험 과목만 공부한다
			List<PlanSubject> focus = new ArrayList<>();
			for (PlanSubject s : active) {
				if (s.exam != null && day.equals(s.exam.minusDays(1))) focus.add(s);
			}
			boolean eve = !focus.isEmpty();
			if (!eve) focus = active;
			if (eve && avail == 0) {
				for (PlanSubject s : focus) {
					addFact(facts, off ? "OFF_DAYS" : "TIME_SHORT",
							SUBJECT_NAME.get(s.code) + " 시험 전날 " + fmtKo(day) + "에 공부할 수 있는 시간이 없음");
				}
			}

			// 인강은 요일에 맞춰 먼저 자리 잡는다 (점검 구간에는 새 강의를 넣지 않는다)
			Map<String, Integer> lectureSum = new LinkedHashMap<>();
			List<Map<String, Object>> lectures = new ArrayList<>();
			int used = 0;
			for (PlanSubject s : active) {
				Map<String, Object> sec = sectionOn(s, day);
				if (sec == null || !"NORMAL".equals(text(sec.get("kind")))) continue;
				Set<String> inSection = allocKeys(sec);
				for (Map<String, Object> it : s.items.values()) {
					int min = intOf(it.get("lectureMinutes"));
					if (!"LECTURE".equals(text(it.get("itemType"))) || min <= 0) continue;
					if (!(it.get("lectureDays") instanceof List) || !((List<?>) it.get("lectureDays")).contains(wd)) continue;
					if (!inSection.contains(text(it.get("itemKey")))) continue;

					String itemName = text(it.get("name"));
					String label = itemName.contains(SUBJECT_NAME.get(s.code)) ? itemName : SUBJECT_NAME.get(s.code) + " " + itemName;
					String why = null;
					if (off) why = "OFF_DAYS";
					else if (!focus.contains(s)) why = "EXAM_SCHEDULE";
					else if (used + min > avail) why = "TIME_SHORT";
					if (why != null) {
						skipped.computeIfAbsent(why + "|" + label, k -> new ArrayList<>()).add(day);
						continue;
					}
					used += min;
					lectureSum.merge(s.code, min, Integer::sum);
					Map<String, Object> lec = new LinkedHashMap<>();
					lec.put("subject", s.code);
					lec.put("itemKey", text(it.get("itemKey")));
					lec.put("minutes", min);
					lectures.add(lec);
				}
			}

			// 비율대로 받을 몫에서 인강을 뺀 만큼만 더 받는다. 인강이 몫보다 크면 나머지 시간은 다른 과목에 간다
			Map<String, Integer> weights = new LinkedHashMap<>();
			for (PlanSubject s : focus) weights.put(s.code, s.pct);
			Map<String, Integer> target = splitByWeight(avail, weights);
			Map<String, Integer> want = new LinkedHashMap<>();
			for (PlanSubject s : focus) {
				want.put(s.code, Math.max(0, target.get(s.code) - lectureSum.getOrDefault(s.code, 0)));
			}
			Map<String, Integer> extra = splitByWeight(avail - used, want);

			Map<String, Object> minutes = new LinkedHashMap<>();
			for (PlanSubject s : focus) {
				int m = lectureSum.getOrDefault(s.code, 0) + extra.get(s.code);
				minutes.put(s.code, m);
				totals.merge(s.code, m, Integer::sum);
			}

			Map<String, Object> row = new LinkedHashMap<>();
			row.put("date", day.toString());
			row.put("weekday", wd);
			row.put("off", off);
			row.put("available", avail);
			row.put("eve", eve);
			row.put("minutes", minutes);
			row.put("lectures", lectures);
			days.add(row);
		}

		// 3) 5-B에 넘길 확인할 점 (사실 문장만 만든다)
		if (offCount > 0) addFact(facts, "OFF_DAYS", "쉬는 날 " + offCount + "일은 배정에서 뺌");
		Map<String, String> reasonText = Map.of(
				"OFF_DAYS", "쉬는 날이라 건너뜀",
				"EXAM_SCHEDULE", "다른 과목의 시험 전날이라 건너뜀",
				"TIME_SHORT", "그날 시간이 모자라 건너뜀");
		for (Map.Entry<String, List<LocalDate>> e : skipped.entrySet()) {
			String[] parts = e.getKey().split("\\|", 2);
			List<String> dates = new ArrayList<>();
			for (LocalDate x : e.getValue()) dates.add(fmtKo(x));
			addFact(facts, parts[0], parts[1] + ": " + String.join(", ", dates) + "은 " + reasonText.get(parts[0]));
		}
		List<Map<String, Object>> issues = new ArrayList<>();
		for (Map.Entry<String, List<String>> e : facts.entrySet()) {
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("kind", e.getKey());
			one.put("facts", e.getValue());
			issues.add(one);
		}

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("days", days);
		result.put("totals", totals);
		result.put("issues", issues);
		return result;
	}
	
	private static final Set<String> ISSUE_KINDS = Set.of("EXAM_SCHEDULE", "OFF_DAYS", "TIME_SHORT", "OVERLAP", "UNBOUGHT");

	/** 5-B: 코드가 찾아 둔 확인할 점(kind, facts)을 카드 제목과 설명으로 바꾼다. body: { subjects: ["KOR", ...], issues: [{kind, facts}] } */
	@Override
	public Map<String, Object> describeIssues(Map<String, Object> body) throws Exception {
		List<String> subjectNames = new ArrayList<>();
		if (body.get("subjects") instanceof List) {
			for (Object o : (List<?>) body.get("subjects")) {
				String name = SUBJECT_NAME.get(text(o));
				if (name == null) throw new IllegalArgumentException("과목 코드가 올바르지 않습니다: " + o);
				subjectNames.add(name);
			}
		}

		List<Map<String, Object>> issues = new ArrayList<>();
		if (body.get("issues") instanceof List) {
			for (Object o : (List<?>) body.get("issues")) {
				Map<?, ?> m = (Map<?, ?>) o;
				String kind = text(m.get("kind"));
				if (!ISSUE_KINDS.contains(kind)) throw new IllegalArgumentException("확인할 점 종류가 올바르지 않습니다: " + kind);
				if (!(m.get("facts") instanceof List) || ((List<?>) m.get("facts")).isEmpty()) {
					throw new IllegalArgumentException("facts가 비었습니다: " + kind);
				}
				Map<String, Object> one = new HashMap<>();
				one.put("kind", kind);
				one.put("facts", m.get("facts"));
				issues.add(one);
			}
		}
		if (issues.size() > 10) throw new IllegalArgumentException("확인할 점이 너무 많습니다");

		if (issues.isEmpty()) {                        // 확인할 점이 없으면 AI를 부르지 않는다
			Map<String, Object> empty = new HashMap<>();
			empty.put("notes", new ArrayList<>());
			empty.put("fallback", false);
			return empty;
		}

		Map<String, Object> py = new HashMap<>();
		py.put("planType", "NAESIN");
		py.put("subjects", subjectNames);
		py.put("issues", issues);
		Map<String, Object> res = pythonClient.post("/issues", py);   // 실패해도 파이썬이 대체값을 주므로 한 번만 부른다

		Object raw = res.get("notes");
		if (!(raw instanceof List) || ((List<?>) raw).size() != issues.size()) {
			throw new IllegalStateException("노트 개수 불일치");
		}
		List<?> got = (List<?>) raw;
		for (int i = 0; i < issues.size(); i++) {
			Map<?, ?> g = (Map<?, ?>) got.get(i);
			if (!issues.get(i).get("kind").equals(g.get("kind"))) throw new IllegalStateException("kind 순서 불일치");
			if (text(g.get("title")).isEmpty() || text(g.get("desc")).isEmpty()) throw new IllegalStateException("title이나 desc가 비었습니다");
		}
		return res;
	}
	
	/**
	 * 초안 만들기: 6번 학습 제안 → 5-A 이름 다듬기 → 코드 배분 → 5-B 확인할 점.
	 * 파이썬 호출이 실패해도 초안은 만들어지게 단계마다 따로 감싼다. 코드 배분만은 실패하면 그대로 던진다.
	 *
	 * body: allocateSlots 입력과 같고(dayMinutes, offWeekdays, offRanges, subjects[...]),
	 *       today, planType을 더 받는다.
	 *       subjects[].items[]에는 itemKey, itemType, name, bookKind, note, scopeText, lectureDays, lectureMinutes를 담는다.
	 */
	@Override
	public Map<String, Object> draft(Map<String, Object> body) throws Exception {
		List<Map<String, Object>> subjects = new ArrayList<>();
		for (Object o : (List<?>) body.get("subjects")) subjects.add((Map<String, Object>) o);

		// 1) 6번 학습 제안 (과목 전체를 한 번에). 실패하면 빈 목록
		Map<String, Object> suggestions = new LinkedHashMap<>();
		try {
			Map<String, Object> req = new LinkedHashMap<>();
			req.put("today", body.get("today"));
			req.put("subjects", subjects);
			suggestions = suggest(req);
		} catch (Exception e) {
			suggestions.put("suggestions", new ArrayList<>());
			suggestions.put("fallback", true);
		}

		// 2) 5-A 이름 다듬기 (과목별). 실패하면 그 과목은 라벨 없이 간다 (allocateSlots가 항목 이름으로 대신함)
		Map<String, Object> labels = new LinkedHashMap<>();
		boolean labelFallback = false;
		for (Map<String, Object> s : subjects) {
			try {
				List<Map<String, Object>> items = new ArrayList<>();
				for (Object o : (List<?>) s.get("items")) {
					Map<?, ?> it = (Map<?, ?>) o;
					Map<String, Object> one = new LinkedHashMap<>();
					one.put("itemKey", it.get("itemKey"));
					one.put("itemName", it.get("name"));
					one.put("itemType", it.get("itemType"));
					one.put("bookKind", it.get("bookKind"));
					one.put("note", it.get("note"));
					items.add(one);
				}
				Map<String, Object> req = new LinkedHashMap<>();
				req.put("subject", s.get("subject"));
				req.put("items", items);
				Map<String, Object> res = labelItems(req);
				if (Boolean.TRUE.equals(res.get("fallback"))) labelFallback = true;
				for (Object o : (List<?>) res.get("items")) {
					Map<?, ?> r = (Map<?, ?>) o;
					Map<String, Object> lv = new LinkedHashMap<>();
					lv.put("label", r.get("label"));
					lv.put("verb", r.get("verb"));
					labels.put(text(r.get("itemKey")), lv);
				}
			} catch (Exception e) {
				labelFallback = true;
			}
		}

		// 3) 코드 배분 (날짜별 슬롯 + 확인할 점)
		Map<String, Object> alloc = new LinkedHashMap<>(body);
		alloc.put("labels", labels);
		Map<String, Object> result = allocateSlots(alloc);

		// 4) 5-B 확인할 점. 실패하면 notes만 비운다
		List<String> codes = new ArrayList<>();
		for (Map<String, Object> s : subjects) codes.add(text(s.get("subject")));
		Object issues = result.get("issues");
		List<?> noteList = new ArrayList<>();
		boolean noteFallback = false;
		if (issues instanceof List && !((List<?>) issues).isEmpty()) {
			try {
				Map<String, Object> req = new LinkedHashMap<>();
				req.put("subjects", codes);
				req.put("issues", issues);
				Map<String, Object> res = describeIssues(req);
				noteList = (List<?>) res.get("notes");
				noteFallback = Boolean.TRUE.equals(res.get("fallback"));
			} catch (Exception e) {
				noteFallback = true;
			}
		}

		result.put("notes", noteList);
		result.put("suggestions", suggestions.get("suggestions"));
		List<?> sg = suggestions.get("suggestions") instanceof List ? (List<?>) suggestions.get("suggestions") : new ArrayList<>();
		((Map<String, Object>) result.get("taskCount")).put("suggest", sg.size());
		Map<String, Object> fb = new LinkedHashMap<>();
		fb.put("suggest", Boolean.TRUE.equals(suggestions.get("fallback")));
		fb.put("label", labelFallback);
		fb.put("issues", noteFallback);
		result.put("fallback", fb);
		return result;
	}
	
	 
		// ───────────────────── 코드 배분 2단계: 날짜별 과목 분 → 항목별 할 일(슬롯) ─────────────────────
		private static final Pattern SLICE_RE = Pattern.compile("^(\\D*?)(\\d+)\\s*[~\\-]\\s*(\\d+)(\\D*)$");
	 
		private static class Slot {
			String code, itemKey = "", kind, range = "";
			String piece;                    // null이면 범위를 자르지 않는 항목(구간 범위 문구를 그대로 쓴다)
			int sectionNo, minutes;
			boolean fixed;                   // 요일 고정 인강
		}
	 
		private static boolean isFixedLecture(Map<String, Object> it) {
			return it != null && "LECTURE".equals(text(it.get("itemType"))) && intOf(it.get("lectureMinutes")) > 0
					&& it.get("lectureDays") instanceof List && !((List<?>) it.get("lectureDays")).isEmpty();
		}
	 
		private static Map<String, Object> sectionContaining(List<Map<String, Object>> secs, LocalDate day) {
			if (secs == null) return null;
			for (Map<String, Object> sec : secs) {
				LocalDate a = LocalDate.parse(text(sec.get("startDate")));
				LocalDate b = LocalDate.parse(text(sec.get("endDate")));
				if (!day.isBefore(a) && !day.isAfter(b)) return sec;
			}
			return null;
		}
	 
		private static Map<String, Object> allocOf(Map<String, Object> sec, String key) {
			if (sec.get("allocations") instanceof List) {
				for (Object a : (List<?>) sec.get("allocations")) {
					Map<String, Object> m = (Map<String, Object>) a;
					if (key.equals(text(m.get("itemKey")))) return m;
				}
			}
			return null;
		}
	 
		private static Slot newSlot(String code, String key, Map<String, Object> sec, boolean fixed) {
			Slot s = new Slot();
			s.code = code;
			s.itemKey = key;
			s.fixed = fixed;
			s.kind = text(sec.get("kind"));
			s.sectionNo = intOf(sec.get("sectionNo"));
			Map<String, Object> a = allocOf(sec, key);
			s.range = a == null ? "" : text(a.get("rangeText"));
			return s;
		}
	 
		private static String slotKey(Slot s) {
			return s.code + "|" + s.sectionNo + "|" + s.itemKey;
		}
	 
		/** 구간 범위("1~6단원", "p.20~80")를 이 슬롯이 차지할 몫만큼 자른다. 숫자 범위가 하나가 아니면 null, 몫이 비면 "" */
		private static String slicePiece(String range, int cum, int minutes, int total) {
			Matcher mt = SLICE_RE.matcher(range.trim());
			if (!mt.matches() || total <= 0) return null;
			int from = Integer.parseInt(mt.group(2)), to = Integer.parseInt(mt.group(3));
			if (to < from) return null;
			int n = to - from + 1;
			int lo = (int) Math.round((double) n * cum / total);
			int hi = (int) Math.round((double) n * (cum + minutes) / total);
			if (hi <= lo) return "";
			int a = from + lo, b = from + hi - 1;
			return a == b ? mt.group(1) + a + mt.group(4) : mt.group(1) + a + "~" + b + mt.group(4);
		}
	 
		private static Map<String, Object> slotRow(Slot s, Map<String, Map<String, Map<String, Object>>> itemsOf, Map<?, ?> labels) {
			Map<String, Object> item = itemsOf.getOrDefault(s.code, new HashMap<>()).get(s.itemKey);
			String title;
			if (s.itemKey.isEmpty()) {
				title = SUBJECT_NAME.get(s.code) + " 공부";
			} else {
				Object lv = labels.get(s.itemKey);
				String label = lv instanceof Map ? text(((Map<?, ?>) lv).get("label")) : "";
				String verb = lv instanceof Map ? text(((Map<?, ?>) lv).get("verb")) : "";
				if (label.isEmpty()) label = item == null ? s.itemKey : text(item.get("name"));
				if (verb.isEmpty()) verb = (item != null && "LECTURE".equals(text(item.get("itemType")))) ? "듣기" : "정리";
				String shown = s.piece != null ? s.piece : s.range;
				String tail = "FINAL_CHECK".equals(s.kind) ? " 복습" : (shown.isEmpty() ? "" : " " + shown) + " " + verb;
				if (label.length() + tail.length() > 30) {                       // 30자를 넘으면 이름을 줄인다
					label = label.substring(0, Math.max(1, Math.min(label.length(), 30 - tail.length())));
				}
				title = label + tail;
			}
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("subject", s.code);
			row.put("itemKey", s.itemKey.isEmpty() ? null : s.itemKey);
			row.put("itemType", item == null ? null : item.get("itemType"));
			row.put("title", title);
			row.put("minutes", s.minutes);
			row.put("fixed", s.fixed);
			return row;
		}
	 
		/**
		 * 코드 배분 2단계. allocateDays 결과의 날짜별 과목 분을 항목별 할 일(slots)로 쪼갠다.
		 * body: allocateDays 입력 + labels({ itemKey: { label, verb } }).
		 * 반환: allocateDays 결과에 days[].slots와 taskCount({ mine, suggest })를 더한 것
		 */
		@Override
		public Map<String, Object> allocateSlots(Map<String, Object> body) throws Exception {
			Map<String, Object> result = allocateDays(body);
			List<Map<String, Object>> days = (List<Map<String, Object>>) result.get("days");
			Map<?, ?> labels = body.get("labels") instanceof Map ? (Map<?, ?>) body.get("labels") : new HashMap<>();
	 
			// 과목별 구간과 항목 찾아보기 표
			Map<String, List<Map<String, Object>>> sectionsOf = new HashMap<>();
			Map<String, Map<String, Map<String, Object>>> itemsOf = new HashMap<>();
			for (Object o : (List<?>) body.get("subjects")) {
				Map<?, ?> m = (Map<?, ?>) o;
				String code = text(m.get("subject"));
				List<Map<String, Object>> secs = new ArrayList<>();
				if (m.get("sections") instanceof List) {
					for (Object x : (List<?>) m.get("sections")) secs.add((Map<String, Object>) x);
				}
				Map<String, Map<String, Object>> its = new HashMap<>();
				if (m.get("items") instanceof List) {
					for (Object x : (List<?>) m.get("items")) {
						Map<String, Object> it = (Map<String, Object>) x;
						its.put(text(it.get("itemKey")), it);
					}
				}
				sectionsOf.put(code, secs);
				itemsOf.put(code, its);
			}
	 
			// 1) 날짜·과목마다 슬롯 만들기: 고정 인강은 그대로, 남은 분은 구간의 portionPct대로 나눈다
			List<List<Slot>> perDay = new ArrayList<>();
			for (Map<String, Object> row : days) {
				LocalDate day = LocalDate.parse(text(row.get("date")));
				Map<?, ?> minutes = (Map<?, ?>) row.get("minutes");
				List<?> lectures = row.get("lectures") instanceof List ? (List<?>) row.get("lectures") : new ArrayList<>();
				List<Slot> slots = new ArrayList<>();
				for (Map.Entry<?, ?> e : minutes.entrySet()) {
					String code = text(e.getKey());
					int total = intOf(e.getValue());
					if (total <= 0) continue;
					Map<String, Object> sec = sectionContaining(sectionsOf.get(code), day);
					if (sec == null) {                                   // 구간 밖 날짜: 이름 없는 할 일 하나로 둔다
						Slot g = new Slot();
						g.code = code;
						g.minutes = total;
						slots.add(g);
						continue;
					}
					boolean check = "FINAL_CHECK".equals(text(sec.get("kind")));
					Map<String, Map<String, Object>> its = itemsOf.getOrDefault(code, new HashMap<>());
	 
					int lectureSum = 0;
					for (Object l : lectures) {
						Map<?, ?> lm = (Map<?, ?>) l;
						if (!code.equals(text(lm.get("subject")))) continue;
						Slot s = newSlot(code, text(lm.get("itemKey")), sec, true);
						s.minutes = intOf(lm.get("minutes"));
						lectureSum += s.minutes;
						slots.add(s);
					}
	 
					Map<String, Integer> weights = new LinkedHashMap<>();   // 고정 인강을 뺀 항목들의 비율. null은 -1로 표시
					if (sec.get("allocations") instanceof List) {
						for (Object a : (List<?>) sec.get("allocations")) {
							Map<?, ?> am = (Map<?, ?>) a;
							String key = text(am.get("itemKey"));
							if (!check && isFixedLecture(its.get(key))) continue;
							weights.put(key, am.get("portionPct") instanceof Number ? intOf(am.get("portionPct")) : -1);
						}
					}
					int known = 0, knownSum = 0;
					for (int w : weights.values()) {
						if (w >= 0) { known++; knownSum += w; }
					}
					int avg = known == 0 ? 0 : knownSum / known;           // null은 나머지의 평균, 전부 0이면 splitByWeight가 균등하게 나눈다
					for (Map.Entry<String, Integer> w : weights.entrySet()) {
						if (w.getValue() < 0) w.setValue(avg);
					}
	 
					int rest = total - lectureSum;
					if (rest <= 0) continue;
					if (weights.isEmpty()) {
						Slot g = new Slot();
						g.code = code;
						g.minutes = rest;
						slots.add(g);
					} else {
						for (Map.Entry<String, Integer> p : splitByWeight(rest, weights).entrySet()) {
							if (p.getValue() <= 0) continue;
							Slot s = newSlot(code, p.getKey(), sec, false);
							s.minutes = p.getValue();
							slots.add(s);
						}
					}
				}
				perDay.add(slots);
			}
	 
			// 2) 구간 범위 자르기: 같은 (과목, 구간, 항목)의 슬롯을 날짜순으로 보며 누적 분 비율대로 앞에서부터 자른다
			Map<String, Integer> total = new HashMap<>();
			Map<String, Integer> running = new HashMap<>();
			for (List<Slot> ds : perDay) {
				for (Slot s : ds) {
					if (!s.itemKey.isEmpty()) total.merge(slotKey(s), s.minutes, Integer::sum);
				}
			}
			for (List<Slot> ds : perDay) {
				for (Slot s : ds) {
					if (s.itemKey.isEmpty() || "FINAL_CHECK".equals(s.kind)) continue;
					int cum = running.getOrDefault(slotKey(s), 0);
					s.piece = slicePiece(s.range, cum, s.minutes, total.get(slotKey(s)));
					running.put(slotKey(s), cum + s.minutes);
				}
			}
	 
			// 3) 빈 조각 정리와 제목 만들기
			int count = 0;
			for (int i = 0; i < days.size(); i++) {
				Map<String, List<Slot>> byCode = new LinkedHashMap<>();
				for (Slot s : perDay.get(i)) byCode.computeIfAbsent(s.code, c -> new ArrayList<>()).add(s);
	 
				List<Map<String, Object>> out = new ArrayList<>();
				for (List<Slot> g : byCode.values()) {
					List<Slot> empty = new ArrayList<>();
					for (Slot s : g) {
						if ("".equals(s.piece)) empty.add(s);
					}
					g.removeAll(empty);
					for (Slot d : empty) {                               // 빈 조각의 분은 같은 날 같은 과목의 가장 큰 슬롯에 준다
						Slot big = null;
						for (Slot s : g) {
							if (!s.fixed && (big == null || s.minutes > big.minutes)) big = s;
						}
						if (big == null) {
							for (Slot s : g) {
								if (big == null || s.minutes > big.minutes) big = s;
							}
						}
						if (big == null) {                               // 그날 슬롯이 이것뿐이면 구간 범위 전체를 남긴다
							d.piece = d.range;
							g.add(d);
						} else {
							big.minutes += d.minutes;
						}
					}
					for (Slot s : g) out.add(slotRow(s, itemsOf, labels));
				}
				Map<String, Object> row = days.get(i);
				row.put("slots", out);
				row.remove("lectures");                                  // 고정 인강은 이제 slots에 들어 있다
				count += out.size();
			}
	 
			Map<String, Object> taskCount = new LinkedHashMap<>();
			taskCount.put("mine", count);
			taskCount.put("suggest", 0);                                 // draft()가 제안 개수로 채운다
			result.put("taskCount", taskCount);
			return result;
		}
	 
		
		@Override
		@Transactional(rollbackFor = Exception.class)
		public Map<String, Object> confirm(Map<String, Object> req, Long memberId) throws Exception {
			Map<String, Object> body = (Map<String, Object>) req.get("body");
			Map<String, Object> result = (Map<String, Object>) req.get("result");
			if (body == null || result == null
					|| !(body.get("subjects") instanceof List) || ((List<?>) body.get("subjects")).isEmpty()
					|| !(result.get("days") instanceof List)) {
				throw new IllegalArgumentException("초안이 없어요");
			}
	 
			// 이미 진행 중인 내신 플랜이 있으면 만들 수 없다 (컨트롤러가 IllegalStateException을 409로 바꾼다)
			if (planRepository.existsByMember_MemberIdAndPlanTypeAndStatus(memberId, "NAESIN", "ACTIVE")) {
				throw new IllegalStateException("이미 진행 중인 플랜이 있어요");
			}
	 
			List<Map<String, Object>> subjects = (List<Map<String, Object>>) body.get("subjects");
			LocalDate start = null, end = null;
			Map<String, Integer> ratio = new LinkedHashMap<>();
	 
			// 1) 과목별 플랜 + 학습 항목. 항목 id는 할 일의 묶음(study_group_id)으로 쓴다
			Map<String, SubjectPlan> spByCode = new LinkedHashMap<>();
			Map<String, Long> itemIdByKey = new HashMap<>();
			for (Map<String, Object> s : subjects) {
				String code = text(s.get("subject"));
				LocalDate ps = LocalDate.parse(text(s.get("planStart")));
				LocalDate pe = LocalDate.parse(text(s.get("planEnd")));
				if (start == null || ps.isBefore(start)) start = ps;
				if (end == null || pe.isAfter(end)) end = pe;
				ratio.put(code, intOf(s.get("ratioPct")));
	 
				SubjectPlan sp = subjectPlanRepository.save(SubjectPlan.builder()
						.subjectCode(Subject.builder().subjectCode(code).build())
						.milestones(json(s.get("sections")))
						.build());
				spByCode.put(code, sp);
	 
				int sort = 0;
				List<Map<String, Object>> items = s.get("items") instanceof List ? (List<Map<String, Object>>) s.get("items") : new ArrayList<>();
				for (Map<String, Object> it : items) {
					SubjectLearningItem saved = subjectLearningItemRepository.save(SubjectLearningItem.builder()
							.subjectPlan(sp)
							.itemType(text(it.get("itemType")))
							.name(text(it.get("name")))
							.scopeText(text(it.get("scopeText")))
							.lectureDays(it.get("lectureDays") == null ? null : json(it.get("lectureDays")))
							.sortNo(sort++)
							.build());
					itemIdByKey.put(code + "|" + text(it.get("itemKey")), saved.getItemId());
				}
			}
	 
			// 2) 플랜 본체
			Map<String, Object> dm = body.get("dayMinutes") instanceof Map ? (Map<String, Object>) body.get("dayMinutes") : new HashMap<>();
			Map<String, Object> excluded = new LinkedHashMap<>();
			excluded.put("weekdays", body.get("offWeekdays"));
			excluded.put("ranges", body.get("offRanges"));
	 
			Plan plan = Plan.builder()
					.member(Member.builder().memberId(memberId).build())
					.planType("NAESIN")
					.name(req.get("name") == null ? "내신 플랜 " + start.getMonthValue() + "/" + start.getDayOfMonth() : text(req.get("name")))
					.status("ACTIVE")
					.startDate(start)
					.endDate(end)
					.endExam(req.get("endExamId") == null ? null : ExamSchedule.builder().scheduleId(((Number) req.get("endExamId")).longValue()).build())
					.monMinutes(intOf(dm.get("월"))).tueMinutes(intOf(dm.get("화"))).wedMinutes(intOf(dm.get("수")))
					.thuMinutes(intOf(dm.get("목"))).friMinutes(intOf(dm.get("금")))
					.satMinutes(intOf(dm.get("토"))).sunMinutes(intOf(dm.get("일")))
					.ratioPct(json(ratio))
					.aiRatioPct(json(req.get("aiRatioPct")))
					.aiSummary(req.get("aiSummary") == null ? null : text(req.get("aiSummary")))
					.excludedDates(json(excluded))
					.korSubjectPlan(spByCode.get("KOR"))
					.engSubjectPlan(spByCode.get("ENG"))
					.mathSubjectPlan(spByCode.get("MATH"))
					.build();
			plan = planRepository.save(plan);
	 
			// 3) 날짜별 할 일 (내 학습 슬롯)
			List<Study> studies = new ArrayList<>();
			for (Map<String, Object> day : (List<Map<String, Object>>) result.get("days")) {
				if (!(day.get("slots") instanceof List)) continue;
				LocalDate d = LocalDate.parse(text(day.get("date")));
				for (Map<String, Object> slot : (List<Map<String, Object>>) day.get("slots")) {
					String code = text(slot.get("subject"));
					Long group = itemIdByKey.get(code + "|" + text(slot.get("itemKey")));
	 
					// 교재·범위 없이 시간만 배정된 슬롯("국어 공부"): 과목마다 이름뿐인 항목을 하나 만들어 그 id로 묶는다
					if (group == null && text(slot.get("itemKey")).isEmpty()) {
						group = subjectLearningItemRepository.save(SubjectLearningItem.builder()
								.subjectPlan(spByCode.get(code))
								.itemType("GENERAL")
								.name(SUBJECT_NAME.get(code) + " 공부")
								.build()).getItemId();
						itemIdByKey.put(code + "|", group);     // 같은 과목의 다음 빈 슬롯은 이 id를 다시 쓴다
					}
					if (group == null) throw new IllegalArgumentException("할 일의 교재를 찾을 수 없어요: " + text(slot.get("title")));
	 
					studies.add(Study.builder()
							.studyGroupId(group)
							.plan(plan)
							.subjectPlan(spByCode.get(code))
							.category(slot.get("itemType") == null ? null : text(slot.get("itemType")))
							.title(text(slot.get("title")))
							.studyDate(d)
							.estMinutes(intOf(slot.get("minutes")))
							.build());
				}
			}
			studyRepository.saveAll(studies);
	 
			// 4) 범위 제안 (일정에 넣지 않고 제안으로만 저장)
			int suggestN = 0;
			if (result.get("suggestions") instanceof List) {
				for (Map<String, Object> sg : (List<Map<String, Object>>) result.get("suggestions")) {
					SubjectPlan sp = spByCode.get(text(sg.get("subject")));
					if (sp == null) continue;
					planSuggestionRepository.save(PlanSuggestion.builder()
							.subjectPlan(sp)
							.originType("SCOPE")                  // 임시 값. 정해지면 바꾼다
							.title(text(sg.get("title")))
							.reason(sg.get("reason") == null ? null : text(sg.get("reason")))
							.build());
					suggestN++;
				}
			}
	 
			Map<String, Object> out = new HashMap<>();
			out.put("planId", plan.getPlanId());
			out.put("studyCount", studies.size());
			out.put("suggestCount", suggestN);
			return out;
		}

}
