package com.nabi.service.plan;

import java.io.File;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.Jokbo;
import com.nabi.entity.JokboItem;
import com.nabi.entity.Member;
import com.nabi.util.PythonClient;

/**
 * 족보 제안: 우리 학교 · 같은 학년 · 같은 시험(학기 + 중간/기말)의 승인된 족보에서 자주 나온 단원을 골라 "족보 연계" 제안을 만든다.
 * 1) 문항마다 단원·유형: 족보 분석이 저장해 둔 값(jokbo_item)을 쓰고, 분석 전이면 저장된 사진(file_name)을 AI로 읽는다
 * 2) 단원·유형을 학생 교과서 목차의 시험 범위 단원에 잇는다 (이어지지 않으면 시험 범위 밖이라 버린다)
 * 3) 몇 회, 몇 문제 나왔는지는 코드가 세고, AI는 이유와 단계 글만 쓴다
 * 같은 시험을 여러 명이 올려도 한 번으로 센다
 */
@Service
public class PlanJokboService {

	static final String SUBJECT = "MATH";                    // 지금은 수학만 반영한다 (화면 문구와 같게)
	private static final int MAX_EXAMS = 5;                  // 최근 시험 몇 회까지 볼지
	private static final int MIN_COUNT = 2;                  // 이보다 적게 나온 단원은 "자주 나온 단원"으로 보지 않는다
	private static final int MAX_RECOMMEND = 2;              // 일정에 넣는 족보 제안 상한
	private static final int REC_PER_DAYS = 7;               // 일정에 넣는 족보 제안 하나당 일수
	private static final int EXTRA_OFFER = 1;                // 제안 칸에만 두는 개수
	private static final int KINDS = 3;                      // 제안마다 남기는 자주 나온 유형 수

	private static final ObjectMapper OM = new ObjectMapper();
	// 사진으로 읽은 결과. 족보 사진은 바뀌지 않으므로 서버가 켜져 있는 동안 다시 읽지 않는다 (jokbo_item에는 저장하지 않는다)
	private static final Map<Long, List<Q>> PHOTO_READ = new ConcurrentHashMap<>();

	@Autowired
	private PythonClient pythonClient;

	@PersistenceContext
	private EntityManager em;

	@Value("${dupload}")
	private String dupload;

	/** 족보 문항 하나 */
	static class Q {
		String unit, kind;
		boolean essay;

		Q(String unit, String kind, boolean essay) {
			this.unit = unit;
			this.kind = kind;
			this.essay = essay;
		}
	}

	/** 시험 한 회. items가 비어 있으면 files의 사진을 읽어야 한다 */
	static class Exam {
		Long jokboId;
		int year;
		List<String> files = new ArrayList<>();
		List<Q> items = new ArrayList<>();
	}

	/** 시험 범위의 목차 단원 하나 */
	static class Unit {
		String itemKey, name, label;                         // label: AI에 보여 주는 이름 (아래 중단원 이름을 붙인다)
		int count, essay;
		Set<Integer> years = new LinkedHashSet<>();
		Map<String, Integer> kinds = new LinkedHashMap<>();
	}

	/**
	 * 족보 제안 만들기를 시작한다. DB는 여기서 읽고 AI는 뒤에서 부른다(기다리는 동안 범위 제안을 같이 만든다).
	 * 반영할 족보가 없거나 실패하면 빈 목록이다. 족보 때문에 플랜 만들기가 실패하지 않는다
	 */
	CompletableFuture<List<Map<String, Object>>> start(Map<String, Object> body, Long memberId, String planType, List<String> skipTopics) {
		CompletableFuture<List<Map<String, Object>>> none = CompletableFuture.completedFuture(new ArrayList<>());
		try {
			Object applied = body.get("appliedData");
			if (memberId == null || !"NAESIN".equals(planType) || !(applied instanceof Map)
					|| !Boolean.TRUE.equals(((Map<?, ?>) applied).get("jokbo"))) return none;
			Map<?, ?> subject = null;
			for (Object o : (List<?>) body.get("subjects")) {
				if (o instanceof Map && SUBJECT.equals(((Map<?, ?>) o).get("subject"))) subject = (Map<?, ?>) o;
			}
			if (subject == null || PlanMakeServiceImpl.text(subject.get("examDate")).isEmpty()) return none;
			List<Unit> units = unitsInRange(subject, skipTopics);
			if (units.isEmpty()) return none;
			LocalDate examDate = LocalDate.parse(PlanMakeServiceImpl.text(subject.get("examDate")));
			List<Exam> exams = loadExams(memberId, examDate);
			if (exams.isEmpty()) return none;
			LocalDate today = LocalDate.parse(PlanMakeServiceImpl.text(body.get("today")));
			long days = ChronoUnit.DAYS.between(today, examDate);
			return CompletableFuture.supplyAsync(() -> {
				try {
					return build(exams, units, examName(examDate), days);
				} catch (Exception e) {
					System.out.println("[jokbo] 제안 실패: " + e.getMessage());
					return new ArrayList<>();
				}
			});
		} catch (Exception e) {
			System.out.println("[jokbo] 제안 실패: " + e.getMessage());
			return none;
		}
	}

	/** 시험일로 정한 학기와 시험 종류 { 학기, "MIDTERM"·"FINAL" }. 족보 경향 화면과 같은 기준이다 */
	static Object[] examOf(LocalDate d) {
		int m = d.getMonthValue();
		if (m >= 3 && m <= 4) return new Object[] { 1, "MIDTERM" };
		if (m >= 5 && m <= 7) return new Object[] { 1, "FINAL" };
		if (m >= 8 && m <= 10) return new Object[] { 2, "MIDTERM" };
		return new Object[] { 2, "FINAL" };
	}

	private static String examName(LocalDate d) {
		Object[] e = examOf(d);
		return e[0] + "학기 " + ("FINAL".equals(e[1]) ? "기말" : "중간");
	}

	/** 시험 범위에 든 목차 단원. 범위 제안과 같은 기준으로 고르고, skipTopics(레벨테스트가 맡은 단원)는 뺀다 */
	static List<Unit> unitsInRange(Map<?, ?> subject, List<String> skipTopics) {
		List<Unit> out = new ArrayList<>();
		Set<String> seen = new LinkedHashSet<>();
		if (!(subject.get("items") instanceof List)) return out;
		for (Object o : (List<?>) subject.get("items")) {
			if (!(o instanceof Map)) continue;
			Map<?, ?> it = (Map<?, ?>) o;
			if (!"RANGE".equals(it.get("itemType"))) continue;
			int[] range = PlanMakeServiceImpl.unitRange(PlanMakeServiceImpl.text(it.get("scopeText")));
			for (String name : PlanMakeServiceImpl.tocUnitsInRange(it.get("toc"), range)) {
				if (!seen.add(name) || skipTopics.stream().anyMatch(t -> PlanMakeServiceImpl.sameUnit(t, name))) continue;
				Unit u = new Unit();
				u.itemKey = PlanMakeServiceImpl.text(it.get("itemKey"));
				u.name = name;
				List<String> subs = subUnits(it.get("toc"), name);
				u.label = subs.isEmpty() ? name : name + " (" + String.join(", ", subs) + ")";
				out.add(u);
			}
		}
		return out;
	}

	/** 목차에서 그 단원 아래에 있는 중단원(level 2) 이름 */
	private static List<String> subUnits(Object toc, String name) {
		List<String> out = new ArrayList<>();
		boolean in = false;
		for (Object o : (List<?>) ((Map<?, ?>) toc).get("units")) {
			if (!(o instanceof Map)) continue;
			String n = PlanMakeServiceImpl.text(((Map<?, ?>) o).get("name"));
			if (PlanMakeServiceImpl.intOf(((Map<?, ?>) o).get("level")) == 2) {
				if (in && !n.isEmpty()) out.add(n);
			} else {
				if (in) break;
				in = n.equals(name);
			}
		}
		return out;
	}

	private List<Exam> loadExams(Long memberId, LocalDate examDate) throws Exception {
		Member m = em.find(Member.class, memberId);
		if (m == null || m.getSchool() == null || m.getGrade() == null) return new ArrayList<>();
		Object[] e = examOf(examDate);
		// 승인 상태: 관리자 화면은 APPROVE로 저장하고 족보 화면은 APPROVED를 본다. 둘 다 승인으로 본다
		List<Jokbo> jokbos = em.createQuery("select j from Jokbo j where j.status in ('APPROVED', 'APPROVE')"
				+ " and j.school.schoolId = :school and j.subjectCode.subjectCode = :subject"
				+ " and j.grade = :grade and j.semester = :semester and j.examType = :type", Jokbo.class)
				.setParameter("school", m.getSchool().getSchoolId()).setParameter("subject", SUBJECT)
				.setParameter("grade", m.getGrade()).setParameter("semester", e[0]).setParameter("type", e[1])
				.getResultList();
		if (jokbos.isEmpty()) return new ArrayList<>();
		Map<Long, List<Q>> items = new HashMap<>();
		for (JokboItem i : em.createQuery("select i from JokboItem i where i.jokbo in :jokbos and i.unitName is not null", JokboItem.class)
				.setParameter("jokbos", jokbos).getResultList()) {
			items.computeIfAbsent(i.getJokbo().getJokboId(), k -> new ArrayList<>())
					.add(new Q(i.getUnitName(), i.getItemKind(), "ESSAY".equals(i.getItemType())));
		}
		List<Exam> all = new ArrayList<>();
		for (Jokbo j : jokbos) {
			Exam x = new Exam();
			x.jokboId = j.getJokboId();
			x.year = j.getYear();
			for (Object n : OM.readValue(j.getFileName(), List.class)) x.files.add(String.valueOf(n));
			x.items = items.getOrDefault(j.getJokboId(), new ArrayList<>());
			all.add(x);
		}
		return pickExams(all);
	}

	/** 같은 시험(연도)은 하나만 남기고 최근 것부터 MAX_EXAMS회. 분석된 문항이 많은 족보, 없으면 사진이 많은 족보를 고른다 */
	static List<Exam> pickExams(List<Exam> all) {
		Map<Integer, Exam> best = new HashMap<>();
		Comparator<Exam> better = Comparator.<Exam>comparingInt(x -> x.items.size()).thenComparingInt(x -> x.files.size());
		for (Exam x : all) best.merge(x.year, x, (a, b) -> better.compare(b, a) > 0 ? b : a);
		List<Exam> out = new ArrayList<>(best.values());
		out.sort((a, b) -> b.year - a.year);
		return new ArrayList<>(out.subList(0, Math.min(MAX_EXAMS, out.size())));
	}

	private List<Map<String, Object>> build(List<Exam> exams, List<Unit> units, String examName, long days) throws Exception {
		// 1) 분석 전인 족보는 사진을 읽는다 (한꺼번에). 못 읽은 시험은 세지 않는다
		List<CompletableFuture<Void>> reading = new ArrayList<>();
		for (Exam x : exams) {
			if (x.items.isEmpty()) reading.add(CompletableFuture.runAsync(() -> readPhotos(x)));
		}
		CompletableFuture.allOf(reading.toArray(new CompletableFuture[0])).join();
		List<Exam> read = new ArrayList<>();
		for (Exam x : exams) if (!x.items.isEmpty()) read.add(x);
		if (read.isEmpty()) return new ArrayList<>();

		// 2) 단원·유형을 목차 단원에 잇고 센다
		List<Map<String, Object>> kinds = kindList(read);
		List<String> labels = new ArrayList<>();
		for (Unit u : units) labels.add(u.label);
		Map<String, Object> req = new HashMap<>();
		req.put("subject", SUBJECT);
		req.put("units", labels);
		req.put("kinds", kinds);
		count(read, kinds, (List<?>) pythonClient.post("/jokboMatch", req).get("matches"), units);

		// 3) 자주 나온 단원부터 제안 재료로 만들어 이유와 단계를 받는다
		List<Map<String, Object>> rows = new ArrayList<>();
		List<Map<String, Object>> seeds = seeds(units, read.size(), examName, days, rows);
		if (seeds.isEmpty()) return rows;
		Map<String, Object> py = new HashMap<>();
		py.put("planType", "NAESIN");
		py.put("suggestType", "족보 연계");
		py.put("seeds", seeds);
		List<?> got = PlanMakeServiceImpl.validateSuggest(pythonClient.post("/suggest", py), seeds);
		for (int i = 0; i < rows.size(); i++) {
			for (String k : List.of("reason", "tags", "steps")) rows.get(i).put(k, ((Map<?, ?>) got.get(i)).get(k));
		}
		return rows;
	}

	private void readPhotos(Exam x) {
		try {
			List<Q> cached = PHOTO_READ.get(x.jokboId);
			if (cached == null) {
				List<Map<String, Object>> pages = new ArrayList<>();
				for (String name : x.files) {
					Map<String, Object> page = new HashMap<>();
					page.put("photoBase64", Base64.getEncoder().encodeToString(Files.readAllBytes(new File(dupload, name).toPath())));
					page.put("mediaType", name.toLowerCase().endsWith(".png") ? "image/png" : "image/jpeg");
					pages.add(page);
				}
				if (pages.isEmpty()) return;
				Map<String, Object> req = new HashMap<>();
				req.put("subject", SUBJECT);
				req.put("pages", pages);
				cached = new ArrayList<>();
				for (Object o : (List<?>) pythonClient.post("/jokboRead", req).get("items")) {
					Map<?, ?> it = (Map<?, ?>) o;
					cached.add(new Q((String) it.get("unit"), (String) it.get("kind"), "ESSAY".equals(it.get("type"))));
				}
				if (!cached.isEmpty()) PHOTO_READ.put(x.jokboId, cached);
			}
			x.items = cached;
		} catch (Exception e) {
			System.out.println("[jokbo] 사진 읽기 실패 jokbo " + x.jokboId + ": " + e.getMessage());
		}
	}

	private static String kindKey(Q q) {
		return q.unit + "|" + q.kind;
	}

	/** 서로 다른 (단원, 유형)마다 번호를 붙인다. 최근 시험에 나온 것부터 */
	static List<Map<String, Object>> kindList(List<Exam> exams) {
		Map<String, Map<String, Object>> out = new LinkedHashMap<>();
		for (Exam x : exams) {
			for (Q q : x.items) {
				if (q.unit == null && q.kind == null || out.containsKey(kindKey(q))) continue;
				Map<String, Object> one = new LinkedHashMap<>();
				one.put("id", out.size() + 1);
				one.put("unit", q.unit);
				one.put("kind", q.kind);
				out.put(kindKey(q), one);
			}
		}
		return new ArrayList<>(out.values());
	}

	/** 목차 단원마다 나온 시험, 문항 수, 서술형 수, 유형별 문항 수를 센다 */
	static void count(List<Exam> exams, List<Map<String, Object>> kinds, List<?> matches, List<Unit> units) {
		if (matches == null || matches.size() != kinds.size()) throw new IllegalStateException("족보 단원 연결 개수 불일치");
		Map<String, Map<?, ?>> byKey = new HashMap<>();
		for (int i = 0; i < kinds.size(); i++) {
			byKey.put(kinds.get(i).get("unit") + "|" + kinds.get(i).get("kind"), (Map<?, ?>) matches.get(i));
		}
		for (Exam x : exams) {
			for (Q q : x.items) {
				Map<?, ?> g = byKey.get(kindKey(q));
				int no = g == null ? 0 : PlanMakeServiceImpl.intOf(g.get("unitNo"));
				if (no < 1 || no > units.size()) continue;
				Unit u = units.get(no - 1);
				u.count++;
				if (q.essay) u.essay++;
				u.years.add(x.year);
				String kind = PlanMakeServiceImpl.text(g.get("label"));
				if (!kind.isEmpty()) u.kinds.merge(kind, 1, Integer::sum);
			}
		}
	}

	/** 자주 나온 단원부터 제안 재료(반환값)와 제안 줄(rows)을 같은 순서로 만든다 */
	static List<Map<String, Object>> seeds(List<Unit> units, int examCount, String examName, long days, List<Map<String, Object>> rows) {
		List<Unit> often = new ArrayList<>();
		for (Unit u : units) if (u.count >= MIN_COUNT) often.add(u);
		often.sort(Comparator.<Unit>comparingInt(u -> -u.count).thenComparingInt(u -> -u.years.size()));
		int rec = (int) Math.max(1, Math.min(MAX_RECOMMEND, days / REC_PER_DAYS));
		List<Map<String, Object>> seeds = new ArrayList<>();
		for (Unit u : often.subList(0, Math.min(often.size(), rec + EXTRA_OFFER))) {
			List<String> kinds = new ArrayList<>(u.kinds.keySet());
			kinds.sort(Comparator.comparingInt(k -> -u.kinds.get(k)));      // 같은 수면 최근 시험에 나온 유형이 먼저
			boolean repeated = !kinds.isEmpty() && u.kinds.get(kinds.get(0)) > 1;
			if (repeated) kinds.removeIf(k -> u.kinds.get(k) < 2);          // 되풀이된 유형이 있으면 한 번만 나온 유형은 뺀다
			kinds = new ArrayList<>(kinds.subList(0, Math.min(KINDS, kinds.size())));
			String times = examCount + "회 중 " + u.years.size() + "회";
			List<String> facts = new ArrayList<>();
			facts.add("우리 학교 " + examName + " 족보 " + times + "에 나온 단원이에요");   // 글 만들기에 실패하면 이 문장이 이유가 된다
			facts.add("족보에서 모두 " + u.count + "문제가 나옴" + (u.essay > 0 ? " (그중 서술형 " + u.essay + "문제)" : ""));
			if (!kinds.isEmpty()) facts.add((repeated ? "자주 나온 유형: " : "최근에 나온 유형: ") + String.join(" / ", kinds));

			String seedId = SUBJECT + "-J" + (seeds.size() + 1);
			Map<String, Object> seed = new HashMap<>();
			seed.put("seedId", seedId);
			seed.put("subject", SUBJECT);
			seed.put("topic", u.name);
			seed.put("facts", facts);
			seed.put("tagFacts", List.of("족보 " + times, "족보 " + u.count + "문제"));

			Map<String, Object> row = new LinkedHashMap<>();
			row.put("seedId", seedId);
			row.put("subject", SUBJECT);
			row.put("itemKey", u.itemKey);
			row.put("topic", u.name);
			row.put("title", u.name + PlanMakeServiceImpl.JOKBO_TITLE_TAIL);
			row.put("originType", "JOKBO");
			row.put("recommended", seeds.size() < rec);
			row.put("jokboKinds", kinds);                                 // 개념 카드와 변형 문제를 만들 때 쓴다
			seeds.add(seed);
			rows.add(row);
		}
		return seeds;
	}
}
