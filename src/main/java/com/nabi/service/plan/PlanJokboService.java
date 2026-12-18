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
 * 족보 제안: 학생이 구매한(또는 직접 올린) 우리 학교 · 같은 학년의 승인된 족보에서 자주 나온 단원을 골라 "족보 연계" 제안을 만든다.
 * 학기 · 중간/기말이 달라도 이번 시험 범위와 겹치는 단원이 있으면 쓴다. 만들기 1단계에서 고른 족보만 본다
 * 1) 문항마다 단원·유형: 족보 분석이 저장해 둔 값(jokbo_item)을 쓰고, 분석 전이면 저장된 사진(file_name)을 AI로 읽는다
 * 2) 단원·유형을 학생 교과서 목차의 시험 범위 단원에 잇는다 (이어지지 않으면 시험 범위 밖이라 버린다)
 * 3) 몇 회, 몇 문제 나왔는지는 코드가 세고, AI는 이유와 단계 글만 쓴다
 * 같은 시험(연도 + 학기 + 중간/기말)을 여러 명이 올려도 한 번으로 세고, 범위와 겹치는 단원이 하나도 없는 시험은 횟수에서 뺀다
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
		int year, semester;
		String type;                                         // MIDTERM, FINAL
		List<String> files = new ArrayList<>();
		List<Q> items = new ArrayList<>();

		/** 같은 시험인지 보는 값 */
		String key() {
			return year + "-" + semester + "-" + type;
		}

		/** 클수록 최근 시험 */
		int order() {
			return year * 10 + semester * 2 + ("FINAL".equals(type) ? 1 : 0);
		}
	}

	/** 시험 범위의 목차 단원 하나 */
	static class Unit {
		String itemKey, name, label;                         // label: AI에 보여 주는 이름 (아래 중단원 이름을 붙인다)
		int count, essay;
		Set<String> exams = new LinkedHashSet<>();           // 이 단원이 나온 시험 (Exam.key)
		Map<String, Integer> kinds = new LinkedHashMap<>();
	}

	/** 만든 결과. info: 초안 화면에 보여 줄 반영 결과 { status, total, exams }. 족보를 쓰지 않는 플랜이면 null */
	static class Made {
		final List<Map<String, Object>> rows;
		final Map<String, Object> info;

		Made(List<Map<String, Object>> rows, Map<String, Object> info) {
			this.rows = rows;
			this.info = info;
		}
	}

	/**
	 * status: USED 반영함 · NO_DATE 수학 시험일이 없음 · NO_TOC 목차나 범위가 없음 · LEVEL_TEST 범위의 단원을 레벨테스트가 모두 맡음
	 *         · NO_OVERLAP 겹치는 단원이 없음 · FEW 겹치지만 자주 나온 단원이 없음 · FAIL 읽지 못함
	 * total: 고른 족보 수. exams: 제안에 쓴 시험과 단원
	 */
	private static Made made(String status, int total, List<Map<String, Object>> rows, List<Map<String, Object>> exams) {
		Map<String, Object> info = new LinkedHashMap<>();
		info.put("status", status);
		info.put("total", total);
		info.put("exams", exams);
		return new Made(rows, info);
	}

	static Made notUsed(String status, int total) {
		return made(status, total, new ArrayList<>(), new ArrayList<>());
	}

	/**
	 * 족보 제안 만들기를 시작한다. DB는 여기서 읽고 AI는 뒤에서 부른다(기다리는 동안 범위 제안을 같이 만든다).
	 * 반영할 족보가 없거나 실패하면 rows가 빈 목록이다. 족보 때문에 플랜 만들기가 실패하지 않는다
	 */
	CompletableFuture<Made> start(Map<String, Object> body, Long memberId, String planType, List<String> skipTopics) {
		try {
			Object applied = body.get("appliedData");
			if (memberId == null || !"NAESIN".equals(planType) || !(applied instanceof Map)
					|| !Boolean.TRUE.equals(((Map<?, ?>) applied).get("jokbo"))) return done(new Made(new ArrayList<>(), null));
			Map<?, ?> subject = null;
			for (Object o : (List<?>) body.get("subjects")) {
				if (o instanceof Map && SUBJECT.equals(((Map<?, ?>) o).get("subject"))) subject = (Map<?, ?>) o;
			}
			if (subject == null) return done(new Made(new ArrayList<>(), null));
			List<Jokbo> jokbos = picked(memberId, ((Map<?, ?>) applied).get("jokboIds"));
			int total = jokbos.size();
			if (total == 0) return done(new Made(new ArrayList<>(), null));

			if (PlanMakeServiceImpl.text(subject.get("examDate")).isEmpty()) return done(notUsed("NO_DATE", total));
			List<Unit> units = unitsInRange(subject, skipTopics);
			if (units.isEmpty()) return done(notUsed(unitsInRange(subject, List.of()).isEmpty() ? "NO_TOC" : "LEVEL_TEST", total));
			LocalDate examDate = LocalDate.parse(PlanMakeServiceImpl.text(subject.get("examDate")));
			List<Exam> exams = pickExams(examsOf(jokbos), examOf(examDate));
			LocalDate today = LocalDate.parse(PlanMakeServiceImpl.text(body.get("today")));
			long days = ChronoUnit.DAYS.between(today, examDate);
			return CompletableFuture.supplyAsync(() -> {
				try {
					return build(exams, units, days, total);
				} catch (Exception e) {
					System.out.println("[jokbo] 제안 실패: " + e.getMessage());
					return notUsed("FAIL", total);
				}
			}, PythonClient.withLogin());   // AI 기록에 로그인한 회원을 남기려고 로그인 정보를 넘김
		} catch (Exception e) {
			System.out.println("[jokbo] 제안 실패: " + e.getMessage());
			return done(notUsed("FAIL", 0));
		}
	}

	private static CompletableFuture<Made> done(Made m) {
		return CompletableFuture.completedFuture(m);
	}

	/** 시험일로 정한 학기와 시험 종류 { 학기, "MIDTERM"·"FINAL" }. 족보 경향 화면과 같은 기준이다 */
	static Object[] examOf(LocalDate d) {
		int m = d.getMonthValue();
		if (m >= 3 && m <= 4) return new Object[] { 1, "MIDTERM" };
		if (m >= 5 && m <= 7) return new Object[] { 1, "FINAL" };
		if (m >= 8 && m <= 10) return new Object[] { 2, "MIDTERM" };
		return new Object[] { 2, "FINAL" };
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
			for (String name : PlanMakeServiceImpl.unitsInScope(it.get("toc"), PlanMakeServiceImpl.text(it.get("scopeText")))) {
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

	/** 쓸 수 있는 족보: 우리 학교 · 같은 학년의 승인된 수학 족보 중 구매했거나 내가 올린 것. 최근 시험부터 */
	private List<Jokbo> usable(Long memberId) {
		Member m = em.find(Member.class, memberId);
		if (m == null || m.getSchool() == null || m.getGrade() == null) return new ArrayList<>();
		// 승인 상태: 관리자 화면은 APPROVE로 저장하고 족보 화면은 APPROVED를 본다. 둘 다 승인으로 본다
		return em.createQuery("select j from Jokbo j where j.status in ('APPROVED', 'APPROVE')"
				+ " and j.school.schoolId = :school and j.subjectCode.subjectCode = :subject and j.grade = :grade"
				// 내가 올린 족보는 살 수 없으므로 그대로 쓴다 (족보 화면에서 볼 수 있는 기준과 같다)
				+ " and (j.member.memberId = :me or exists (select 1 from JokboPurchase p where p.jokbo = j and p.member.memberId = :me))"
				+ " order by j.year desc, j.semester desc, j.examType, j.jokboId desc", Jokbo.class)   // FINAL이 MIDTERM보다 앞
				.setParameter("school", m.getSchool().getSchoolId()).setParameter("subject", SUBJECT)
				.setParameter("grade", m.getGrade()).setParameter("me", memberId)
				.getResultList();
	}

	/** 분석된 문항. 족보 id → 문항들 (분석 전이면 없다) */
	private Map<Long, List<Q>> itemsOf(List<Jokbo> jokbos) {
		Map<Long, List<Q>> items = new HashMap<>();
		if (jokbos.isEmpty()) return items;
		for (JokboItem i : em.createQuery("select i from JokboItem i where i.jokbo in :jokbos and i.unitName is not null", JokboItem.class)
				.setParameter("jokbos", jokbos).getResultList()) {
			items.computeIfAbsent(i.getJokbo().getJokboId(), k -> new ArrayList<>())
					.add(new Q(i.getUnitName(), i.getItemKind(), "ESSAY".equals(i.getItemType())));
		}
		return items;
	}

	/** 만들기 1단계에서 고르는 족보 목록. units는 많이 나온 단원부터이고, 분석 전이면 비어 있다 */
	public List<Map<String, Object>> choices(Long memberId) {
		List<Jokbo> jokbos = usable(memberId);
		Map<Long, List<Q>> items = itemsOf(jokbos);
		List<Map<String, Object>> list = new ArrayList<>();
		for (Jokbo j : jokbos) {
			Map<String, Integer> counts = new LinkedHashMap<>();
			for (Q q : items.getOrDefault(j.getJokboId(), List.of())) counts.merge(q.unit, 1, Integer::sum);
			List<Map<String, Object>> units = new ArrayList<>();
			counts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
					.forEach(e -> units.add(Map.of("name", e.getKey(), "count", e.getValue())));
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("jokboId", j.getJokboId());
			one.put("subject", SUBJECT);
			one.put("year", j.getYear());
			one.put("semester", j.getSemester());
			one.put("examType", j.getExamType());
			one.put("units", units);
			list.add(one);
		}
		return list;
	}

	/** 쓸 수 있는 족보 중 1단계에서 고른 것. ids가 목록이 아니면(옛 요청) 모두 */
	private List<Jokbo> picked(Long memberId, Object ids) {
		List<Jokbo> jokbos = new ArrayList<>(usable(memberId));
		if (ids instanceof List) {
			Set<String> want = new LinkedHashSet<>();
			for (Object o : (List<?>) ids) want.add(String.valueOf(o));
			jokbos.removeIf(j -> !want.contains(String.valueOf(j.getJokboId())));
		}
		return jokbos;
	}

	private List<Exam> examsOf(List<Jokbo> jokbos) throws Exception {
		Map<Long, List<Q>> items = itemsOf(jokbos);
		List<Exam> all = new ArrayList<>();
		for (Jokbo j : jokbos) {
			Exam x = new Exam();
			x.jokboId = j.getJokboId();
			x.year = j.getYear();
			x.semester = j.getSemester();
			x.type = j.getExamType();
			for (Object n : OM.readValue(j.getFileName(), List.class)) x.files.add(String.valueOf(n));
			x.items = items.getOrDefault(j.getJokboId(), new ArrayList<>());
			all.add(x);
		}
		return all;
	}

	/**
	 * 같은 시험(연도 + 학기 + 중간/기말)은 하나만 남긴다. 분석된 문항이 많은 족보, 없으면 사진이 많은 족보를 고른다.
	 * MAX_EXAMS회가 넘으면 이번과 같은 시험(target: { 학기, 종류 })을 먼저, 그다음 최근 시험을 남긴다. 반환 순서는 최근 시험부터
	 */
	static List<Exam> pickExams(List<Exam> all, Object[] target) {
		Map<String, Exam> best = new LinkedHashMap<>();
		Comparator<Exam> better = Comparator.<Exam>comparingInt(x -> x.items.size()).thenComparingInt(x -> x.files.size());
		for (Exam x : all) best.merge(x.key(), x, (a, b) -> better.compare(b, a) > 0 ? b : a);
		List<Exam> out = new ArrayList<>(best.values());
		Comparator<Exam> recent = Comparator.<Exam>comparingInt(x -> -x.order());
		out.sort(Comparator.<Exam>comparingInt(x -> target[0].equals(x.semester) && target[1].equals(x.type) ? 0 : 1).thenComparing(recent));
		out = new ArrayList<>(out.subList(0, Math.min(MAX_EXAMS, out.size())));
		out.sort(recent);
		return out;
	}

	private Made build(List<Exam> exams, List<Unit> units, long days, int total) throws Exception {
		// 1) 분석 전인 족보는 사진을 읽는다 (한꺼번에). 못 읽은 시험은 세지 않는다
		List<CompletableFuture<Void>> reading = new ArrayList<>();
		for (Exam x : exams) {
			if (x.items.isEmpty()) reading.add(CompletableFuture.runAsync(() -> readPhotos(x), PythonClient.withLogin()));
		}
		CompletableFuture.allOf(reading.toArray(new CompletableFuture[0])).join();
		List<Exam> read = new ArrayList<>();
		for (Exam x : exams) if (!x.items.isEmpty()) read.add(x);
		if (read.isEmpty()) return notUsed("FAIL", total);

		// 2) 단원·유형을 목차 단원에 잇고 센다
		List<Map<String, Object>> kinds = kindList(read);
		List<String> labels = new ArrayList<>();
		for (Unit u : units) labels.add(u.label);
		Map<String, Object> req = new HashMap<>();
		req.put("subject", SUBJECT);
		req.put("units", labels);
		req.put("kinds", kinds);
		int examCount = count(read, kinds, (List<?>) pythonClient.post(PlanAiFeature.SUGGEST, "/jokboMatch", req).get("matches"), units);

		// 3) 자주 나온 단원부터 제안 재료로 만들어 이유와 단계를 받는다
		List<Map<String, Object>> rows = new ArrayList<>();
		List<Map<String, Object>> seeds = seeds(units, examCount, days, rows);
		if (seeds.isEmpty()) return notUsed(examCount == 0 ? "NO_OVERLAP" : "FEW", total);
		Map<String, Object> py = new HashMap<>();
		py.put("planType", "NAESIN");
		py.put("suggestType", "족보 연계");
		py.put("seeds", seeds);
		List<?> got = PlanMakeServiceImpl.validateSuggest(pythonClient.post(PlanAiFeature.SUGGEST, "/suggest", py), seeds);
		for (int i = 0; i < rows.size(); i++) {
			for (String k : List.of("reason", "tags", "steps")) rows.get(i).put(k, ((Map<?, ?>) got.get(i)).get(k));
		}
		return made("USED", total, rows, usedExams(read, units, rows));
	}

	/** 제안이 된 단원이 나온 시험과 그 단원들 */
	static List<Map<String, Object>> usedExams(List<Exam> exams, List<Unit> units, List<Map<String, Object>> rows) {
		Set<Object> topics = new LinkedHashSet<>();
		for (Map<String, Object> r : rows) topics.add(r.get("topic"));
		List<Map<String, Object>> out = new ArrayList<>();
		for (Exam x : exams) {
			List<String> names = new ArrayList<>();
			for (Unit u : units) if (topics.contains(u.name) && u.exams.contains(x.key())) names.add(u.name);
			if (names.isEmpty()) continue;
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("jokboId", x.jokboId);
			one.put("year", x.year);
			one.put("semester", x.semester);
			one.put("examType", x.type);
			one.put("units", names);
			out.add(one);
		}
		return out;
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
				for (Object o : (List<?>) pythonClient.post(PlanAiFeature.SUGGEST, "/jokboRead", req).get("items")) {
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

	/** 목차 단원마다 나온 시험, 문항 수, 서술형 수, 유형별 문항 수를 센다. 반환값은 이번 범위와 겹치는 단원이 하나라도 나온 시험 수 */
	static int count(List<Exam> exams, List<Map<String, Object>> kinds, List<?> matches, List<Unit> units) {
		if (matches == null || matches.size() != kinds.size()) throw new IllegalStateException("족보 단원 연결 개수 불일치");
		Map<String, Map<?, ?>> byKey = new HashMap<>();
		for (int i = 0; i < kinds.size(); i++) {
			byKey.put(kinds.get(i).get("unit") + "|" + kinds.get(i).get("kind"), (Map<?, ?>) matches.get(i));
		}
		Set<String> hit = new LinkedHashSet<>();
		for (Exam x : exams) {
			for (Q q : x.items) {
				Map<?, ?> g = byKey.get(kindKey(q));
				int no = g == null ? 0 : PlanMakeServiceImpl.intOf(g.get("unitNo"));
				if (no < 1 || no > units.size()) continue;
				Unit u = units.get(no - 1);
				u.count++;
				if (q.essay) u.essay++;
				u.exams.add(x.key());
				hit.add(x.key());
				String kind = PlanMakeServiceImpl.text(g.get("label"));
				if (!kind.isEmpty()) u.kinds.merge(kind, 1, Integer::sum);
			}
		}
		return hit.size();
	}

	/** 자주 나온 단원부터 제안 재료(반환값)와 제안 줄(rows)을 같은 순서로 만든다 */
	static List<Map<String, Object>> seeds(List<Unit> units, int examCount, long days, List<Map<String, Object>> rows) {
		List<Unit> often = new ArrayList<>();
		for (Unit u : units) if (u.count >= MIN_COUNT) often.add(u);
		often.sort(Comparator.<Unit>comparingInt(u -> -u.count).thenComparingInt(u -> -u.exams.size()));
		int rec = (int) Math.max(1, Math.min(MAX_RECOMMEND, days / REC_PER_DAYS));
		List<Map<String, Object>> seeds = new ArrayList<>();
		for (Unit u : often.subList(0, Math.min(often.size(), rec + EXTRA_OFFER))) {
			List<String> kinds = new ArrayList<>(u.kinds.keySet());
			kinds.sort(Comparator.comparingInt(k -> -u.kinds.get(k)));      // 같은 수면 최근 시험에 나온 유형이 먼저
			boolean repeated = !kinds.isEmpty() && u.kinds.get(kinds.get(0)) > 1;
			if (repeated) kinds.removeIf(k -> u.kinds.get(k) < 2);          // 되풀이된 유형이 있으면 한 번만 나온 유형은 뺀다
			kinds = new ArrayList<>(kinds.subList(0, Math.min(KINDS, kinds.size())));
			String times = examCount == 1 ? "1회" : u.exams.size() == examCount ? examCount + "회 모두" : examCount + "회 중 " + u.exams.size() + "회";   // "1회 중 1회"는 어색하다
			List<String> facts = new ArrayList<>();
			facts.add("우리 학교 족보 " + times + "에 나온 단원이에요");   // 글 만들기에 실패하면 이 문장이 이유가 된다
			facts.add("족보에서 모두 " + u.count + "문제가 나옴" + (u.essay > 0 ? " (그중 서술형 " + u.essay + "문제)" : ""));
			if (!kinds.isEmpty()) facts.add((repeated ? "자주 나온 유형: " : "최근에 나온 유형: ") + String.join(" / ", kinds));

			String seedId = SUBJECT + "-J" + (seeds.size() + 1);
			Map<String, Object> seed = new HashMap<>();
			seed.put("seedId", seedId);
			seed.put("subject", SUBJECT);
			seed.put("topic", PlanMakeServiceImpl.titleTopic(u.name));
			seed.put("facts", facts);
			seed.put("tagFacts", List.of("족보 " + times, "족보 " + u.count + "문제"));

			Map<String, Object> row = new LinkedHashMap<>();
			row.put("seedId", seedId);
			row.put("subject", SUBJECT);
			row.put("itemKey", u.itemKey);
			row.put("topic", u.name);
			row.put("title", PlanMakeServiceImpl.titleTopic(u.name) + PlanMakeServiceImpl.JOKBO_TITLE_TAIL);
			row.put("originType", "JOKBO");
			row.put("recommended", seeds.size() < rec);
			row.put("jokboKinds", kinds);                                 // 개념 카드와 변형 문제를 만들 때 쓴다
			seeds.add(seed);
			rows.add(row);
		}
		return seeds;
	}
}
