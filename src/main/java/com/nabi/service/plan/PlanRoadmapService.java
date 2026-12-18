package com.nabi.service.plan;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.MockScoreArea;
import com.nabi.entity.Roadmap;
import com.nabi.entity.SchoolScoreSubject;

/**
 * 로드맵 목표 반영: 만들기 1단계 "입시 로드맵 목표 반영" 카드의 데이터와, 확정 때 저장할 목표 값 검사.
 * - 로드맵은 팀원 화면(입시 로드맵)이 만든 roadmap 테이블을 읽기만 한다. 내신 플랜 ↔ 수시(SUSI) 로드맵, 정시 플랜 ↔ 정시(JEONGSI) 로드맵
 * - 목표 학교는 content.targets, 기준 학교는 content.baseIdx. 학교마다 목표 하나만 있다 (수시: naesin 내신 평균, 정시: pct 백분위)
 * - 과목별 목표는 로드맵에 칸이 없어서, 수능 최저 글(minRule)에서 "영어 3등급", "국·수 1등급"처럼 읽히는 것만 안내로 준다. 학생이 고치거나 직접 넣는다
 * - 지금 성적: 내신은 가장 최근 학기 성적(과목 이름으로 국영수를 나눠 학점 가중 평균), 정시는 가장 최근 모의고사 영역 등급
 */
@Service
public class PlanRoadmapService {

	private static final ObjectMapper OM = new ObjectMapper();
	private static final List<String> CODES = List.of("KOR", "ENG", "MATH");
	private static final Map<String, String> AREA = Map.of("KOR", "국어", "ENG", "영어", "MATH", "수학");

	@PersistenceContext
	private EntityManager em;

	/** 로드맵 종류: 내신 플랜은 수시 로드맵, 정시 플랜은 정시 로드맵 */
	static String roadmapType(String planType) {
		return "JEONGSI".equals(planType) ? "JEONGSI" : "SUSI";
	}

	/**
	 * 1단계 카드 데이터.
	 * { hasRoadmap, roadmapId, goalKind: "NAESIN"(내신 평균 등급) | "PCT"(백분위), baseIdx,
	 *   targets: [{ idx, univ, major, method, verdict, goal, goalText, goalSrc, guide, subjects: { KOR: 1, ... } }],
	 *   now: { KOR: { grade, from }, ... } }
	 */
	public Map<String, Object> goalInfo(Long memberId, String planType) throws Exception {
		Map<String, Object> out = new LinkedHashMap<>();
		boolean jeongsi = "JEONGSI".equals(planType);
		out.put("goalKind", jeongsi ? "PCT" : "NAESIN");
		out.put("now", jeongsi ? nowMock(memberId) : nowSchool(memberId));

		Roadmap r = current(memberId, planType);
		out.put("hasRoadmap", r != null);
		out.put("roadmapId", r == null ? null : r.getRoadmapId());
		List<Map<String, Object>> targets = new ArrayList<>();
		int baseIdx = -1;
		if (r != null) {
			Map<?, ?> content = OM.readValue(r.getContent(), Map.class);
			if (content.get("baseIdx") instanceof Number) baseIdx = ((Number) content.get("baseIdx")).intValue();
			List<?> raw = content.get("targets") instanceof List ? (List<?>) content.get("targets") : List.of();
			for (int i = 0; i < raw.size(); i++) {
				if (!(raw.get(i) instanceof Map)) continue;
				Map<?, ?> t = (Map<?, ?>) raw.get(i);
				Map<String, Object> one = new LinkedHashMap<>();
				one.put("idx", i);
				one.put("univ", PlanMakeServiceImpl.text(t.get("univ")));
				one.put("major", PlanMakeServiceImpl.text(t.get("major")));
				one.put("method", PlanMakeServiceImpl.text(t.get("method")));
				one.put("verdict", PlanMakeServiceImpl.text(t.get("verdict")));
				Object goal = t.get(jeongsi ? "pct" : "naesin");
				one.put("goal", goal instanceof Number ? round(((Number) goal).doubleValue(), jeongsi ? 1 : 2) : null);
				one.put("goalText", t.get(jeongsi ? "pctText" : "naesinText"));
				one.put("goalSrc", t.get(jeongsi ? "pctSrc" : "naesinSrc"));          // STATS(합격 통계) · CONSULT(상담 표)
				String rule = PlanMakeServiceImpl.text(t.get("minRule"));
				boolean noRule = rule.isEmpty() || rule.contains("확인 필요") || "없음".equals(rule);
				one.put("guide", noRule ? null : rule);
				one.put("subjects", noRule ? Map.of() : subjectGoals(rule));
				targets.add(one);
			}
		}
		if (baseIdx < 0 || baseIdx >= targets.size()) baseIdx = targets.isEmpty() ? -1 : 0;
		out.put("baseIdx", baseIdx);
		out.put("targets", targets);
		return out;
	}

	/** 지금 버전 로드맵. 없으면 null */
	Roadmap current(Long memberId, String planType) {
		List<Roadmap> list = em.createQuery("select r from Roadmap r where r.member.memberId = :m and r.type = :t and r.isCurrent = true"
				+ " order by r.createdAt desc", Roadmap.class)
				.setParameter("m", memberId).setParameter("t", roadmapType(planType)).setMaxResults(1).getResultList();
		return list.isEmpty() ? null : list.get(0);
	}

	// ───────────────────────── 수능 최저 글 → 과목별 등급 안내 ─────────────────────────

	// "영어 3등급", "수학 2등급 이내"
	private static final Pattern ONE = Pattern.compile("(국어|수학|영어)\\s*(\\d)\\s*등급");
	// "국·수 중 1개 포함 1등급 2개 이상", "국어, 수학 각 2등급"
	private static final Pattern GROUP = Pattern.compile("((?:국어|수학|영어|국|수|영)(?:\\s*[·,/]\\s*(?:국어|수학|영어|국|수|영))+)[^,;/]*?(\\d)\\s*등급");

	/** 읽히는 것만 { 과목 코드: 등급 }. "합 5 이내"처럼 합으로 정하는 조건은 과목별로 나눌 수 없어 쓰지 않는다 */
	static Map<String, Integer> subjectGoals(String rule) {
		Map<String, Integer> out = new LinkedHashMap<>();
		String s = rule.replace("한국사", "").replace("수능", "").replace("탐구", "");
		// 조건마다 나눈다. "국어, 수학 각 2등급"처럼 등급이 없는 조각은 다음 조각에 이어 붙인다
		List<String> clauses = new ArrayList<>();
		String buf = "";
		for (String part : s.split("[,;]")) {
			buf = buf.isEmpty() ? part : buf + "," + part;
			if (part.contains("등급") || part.contains("합")) { clauses.add(buf); buf = ""; }
		}
		if (!buf.isEmpty()) clauses.add(buf);
		for (String clause : clauses) {
			if (clause.contains("합")) continue;
			Matcher m = ONE.matcher(clause);
			while (m.find()) out.putIfAbsent(codeOf(m.group(1)), Integer.parseInt(m.group(2)));
			Matcher g = GROUP.matcher(clause);
			while (g.find()) {
				int grade = Integer.parseInt(g.group(2));
				for (String name : g.group(1).split("\\s*[·,/]\\s*")) out.putIfAbsent(codeOf(name.trim()), grade);
			}
		}
		out.keySet().removeIf(k -> k == null);
		out.values().removeIf(v -> v < 1 || v > 9);
		Map<String, Integer> ordered = new LinkedHashMap<>();
		for (String c : CODES) if (out.containsKey(c)) ordered.put(c, out.get(c));
		return ordered;
	}

	private static String codeOf(String name) {
		if (name.startsWith("국")) return "KOR";
		if (name.startsWith("수")) return "MATH";
		if (name.startsWith("영")) return "ENG";
		return null;
	}

	// ───────────────────────── 지금 성적 ─────────────────────────

	/** 내신 과목 이름 → 국영수 코드. 영어를 먼저 본다("영어 독해와 작문"이 국어로 가지 않게) */
	static String schoolCodeOf(String subject) {
		if (subject == null) return null;
		String s = subject.replace(" ", "");
		if (s.contains("영어")) return "ENG";
		if (s.contains("수학") || s.contains("대수") || s.contains("미적분") || s.contains("기하") || s.contains("확률")) return "MATH";
		if (s.contains("국어") || s.contains("문학") || s.contains("독서") || s.contains("화법") || s.contains("언어와매체")) return "KOR";
		return null;
	}

	/** 가장 최근 학기의 과목별 등급 (학점 가중 평균, 소수 첫째 자리). { KOR: { grade, from: "2학년 2학기" } } */
	private Map<String, Object> nowSchool(Long memberId) {
		List<SchoolScoreSubject> rows = em.createQuery("select s from SchoolScoreSubject s where s.member.memberId = :m and s.rankGrade is not null"
				+ " order by s.schoolGrade desc, s.semester desc", SchoolScoreSubject.class)
				.setParameter("m", memberId).getResultList();
		Map<String, Object> out = new LinkedHashMap<>();
		for (String code : CODES) {
			Integer g = null, sem = null;
			double sum = 0, credit = 0;
			for (SchoolScoreSubject s : rows) {
				if (!code.equals(schoolCodeOf(s.getSubject()))) continue;
				if (g == null) { g = s.getSchoolGrade(); sem = s.getSemester(); }
				if (!g.equals(s.getSchoolGrade()) || !sem.equals(s.getSemester())) break;   // 최근 학기만
				int c = s.getCredit() == null || s.getCredit() <= 0 ? 1 : s.getCredit();
				sum += s.getRankGrade() * c;
				credit += c;
			}
			if (credit > 0) out.put(code, Map.of("grade", round(sum / credit, 1), "from", g + "학년 " + sem + "학기"));
		}
		return out;
	}

	/** 가장 최근 모의고사의 영역 등급. { KOR: { grade, from: "11월 모의고사" } } */
	private Map<String, Object> nowMock(Long memberId) {
		List<MockScoreArea> rows = em.createQuery("select a from MockScoreArea a where a.member.memberId = :m and a.grade is not null"
				+ " and a.area in ('국어', '영어', '수학') order by a.examDate desc, a.areaScoreId desc", MockScoreArea.class)
				.setParameter("m", memberId).getResultList();
		Map<String, Object> out = new LinkedHashMap<>();
		for (String code : CODES) {
			for (MockScoreArea a : rows) {
				if (!AREA.get(code).equals(a.getArea())) continue;
				out.put(code, Map.of("grade", a.getGrade().doubleValue(), "from", PlanMakeServiceImpl.text(a.getExamName())));
				break;
			}
		}
		return out;
	}

	private static double round(double v, int scale) {
		return BigDecimal.valueOf(v).setScale(scale, RoundingMode.HALF_UP).doubleValue();
	}

	// ───────────────────────── 확정 때 저장할 값 ─────────────────────────

	/** 확정 요청의 roadmapGoal을 검사해 저장할 값으로. 로드맵 반영을 끈 플랜이면 null */
	static class Goal {
		Roadmap roadmap;                                    // 내 지금 로드맵일 때만
		BigDecimal gradeTarget;                             // 내신 평균 등급(1~9) 또는 백분위(0~100)
		Map<String, BigDecimal> subjects = new LinkedHashMap<>();   // 과목별 목표 등급(1~9)
	}

	Goal goalOf(Map<String, Object> req, Long memberId, String planType) {
		Object applied = req.get("appliedData");
		if (!(applied instanceof Map) || !Boolean.TRUE.equals(((Map<?, ?>) applied).get("roadmap"))) return null;
		if (!(req.get("roadmapGoal") instanceof Map)) return null;
		Map<?, ?> g = (Map<?, ?>) req.get("roadmapGoal");
		Goal out = new Goal();
		Roadmap r = current(memberId, planType);
		if (r != null && g.get("roadmapId") != null && String.valueOf(r.getRoadmapId()).equals(String.valueOf(g.get("roadmapId")))) {
			out.roadmap = r;
			boolean pct = "JEONGSI".equals(planType);
			out.gradeTarget = number(g.get("gradeTarget"), pct ? 0 : 1, pct ? 100 : 9, pct ? 1 : 2);
		}
		if (g.get("subjects") instanceof Map) {
			for (String code : CODES) {
				BigDecimal v = number(((Map<?, ?>) g.get("subjects")).get(code), 1, 9, 1);
				if (v != null) out.subjects.put(code, v);
			}
		}
		return out;
	}

	/** 범위 안의 숫자만. 아니면 null (잘못된 값으로 저장이 실패하지 않게 버린다) */
	private static BigDecimal number(Object v, double min, double max, int scale) {
		if (v == null || String.valueOf(v).isBlank()) return null;
		try {
			double d = Double.parseDouble(String.valueOf(v));
			if (Double.isNaN(d) || d < min || d > max) return null;
			return BigDecimal.valueOf(d).setScale(scale, RoundingMode.HALF_UP);
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
