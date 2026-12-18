package com.nabi.service.plan;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.nabi.repository.GradingResultRepository;
import com.nabi.util.PythonClient;

/**
 * 정시 약점 기반 학습 제안
 *
 * 약점 분석(학습 기록 › 약점 분석)과 같은 쿼리로 문제풀이 채점 결과를 그때그때 읽어 단원별로 센다. 따로 저장하지 않는다
 * - 쓰는 단원: 틀린 문제가 있고, 그 오답을 아직 다 해결하지 않은 단원
 * - 근거가 충분한 단원(틀린 문제 2개 이상, 또는 2문제 이상 풀고 정답률 50% 이하)을 먼저 쓰고, 모자라면 그 아래 단원도 쓴다
 * - 순서: 근거가 충분한 단원 → 정답률 낮은 순 → 틀린 수 많은 순 → 푼 수 많은 순
 * - 레벨테스트가 맡은 단원은 뺀다 (같은 과목·같은 단원이면 레벨테스트 제안만 둔다)
 * 약점 제안 때문에 플랜 만들기가 실패하지 않는다. 실패하면 빈 목록이다
 */
@Service
public class PlanWeakServiceImpl implements PlanWeakService {

	private static final List<String> SUBJECTS = List.of("KOREAN", "ENGLISH", "MATH");   // 약점 분석이 받는 과목
	private static final int STRONG_WRONG = 2;            // 틀린 문제가 이만큼 있으면 근거가 충분하다
	private static final int STRONG_SOLVED = 2;           // 또는 이만큼 풀고
	private static final double STRONG_ACCURACY = 50;     // 정답률이 이 이하면 근거가 충분하다
	private static final int MAX_RECOMMEND = 3;           // 과목마다 일정에 넣는 약점 제안 상한
	private static final int REC_PER_DAYS = 7;            // 일정에 넣는 약점 제안 하나당 일수
	private static final int EXTRA_OFFER = 1;             // 제안 칸에만 두는 개수
	private static final Map<String, String> REASON_LABEL = Map.of(
			"CONCEPT_ERROR", "개념 이해 부족",
			"CALCULATION_ERROR", "계산 실수",
			"CONDITION_MISSED", "문제 조건 누락",
			"ANSWER_MISMATCH", "풀이와 답이 다름",
			"INSUFFICIENT_EVIDENCE", "풀이 근거 부족",
			"INTERPRETATION_ERROR", "문제·지문 해석 실수",
			"BLANK", "답을 쓰지 않음");

	@Autowired
	private GradingResultRepository gradingResultRepository;

	@Autowired
	private PythonClient pythonClient;

	/** 단원 하나의 집계 */
	static class Unit {
		final String name;
		int solved, correct, wrong, resolved;
		final Map<String, Integer> reasons = new HashMap<>();

		Unit(String name) {
			this.name = name;
		}

		double accuracy() {
			return solved == 0 ? 0 : correct * 100.0 / solved;
		}

		/** 근거가 충분한 단원인지 */
		boolean strong() {
			return wrong >= STRONG_WRONG || solved >= STRONG_SOLVED && accuracy() <= STRONG_ACCURACY;
		}

		/** 가장 많이 나온 오답 원인 이름. 없거나 이름을 모르는 원인이면 null */
		String topReason() {
			String top = null;
			for (Map.Entry<String, Integer> e : reasons.entrySet()) {
				if (top == null || e.getValue() > reasons.get(top) || e.getValue().equals(reasons.get(top)) && e.getKey().compareTo(top) < 0) top = e.getKey();
			}
			return top == null ? null : REASON_LABEL.get(top);
		}
	}

	/**
	 * 약점 제안 만들기를 시작한다. DB는 여기서 읽고 AI(이유 글)는 뒤에서 부른다
	 * body: 플랜 만들기 본문 (today, subjects[].subject · planEnd, appliedData.weakness)
	 * skip: 과목마다 레벨테스트가 맡은 단원
	 */
	@Override
	public CompletableFuture<List<Map<String, Object>>> start(Map<String, Object> body, Long memberId, String planType, Map<String, List<String>> skip) {
		try {
			Object applied = body.get("appliedData");
			if (memberId == null || !"JEONGSI".equals(planType) || !(applied instanceof Map)
					|| !Boolean.TRUE.equals(((Map<?, ?>) applied).get("weakness"))) return CompletableFuture.completedFuture(new ArrayList<>());
			LocalDate today = LocalDate.parse(PlanMakeServiceImpl.text(body.get("today")));
			List<Map<String, Object>> seeds = new ArrayList<>();
			List<Map<String, Object>> rows = new ArrayList<>();
			for (Object o : (List<?>) body.get("subjects")) {
				if (!(o instanceof Map)) continue;
				Map<?, ?> s = (Map<?, ?>) o;
				String code = PlanMakeServiceImpl.text(s.get("subject"));
				if (!SUBJECTS.contains(code)) continue;
				String end = PlanMakeServiceImpl.text(s.get("planEnd"));
				long days = end.isEmpty() ? REC_PER_DAYS : ChronoUnit.DAYS.between(today, LocalDate.parse(end)) + 1;
				List<Unit> units = units(memberId, code, skip.getOrDefault(code, List.of()));
				add(code, units, days, seeds, rows);
			}
			if (seeds.isEmpty()) return CompletableFuture.completedFuture(rows);
			return CompletableFuture.supplyAsync(() -> {
				try {
					Map<String, Object> py = new HashMap<>();
					py.put("planType", "JEONGSI");
					py.put("suggestType", "약점 제안");
					py.put("seeds", seeds);
					List<?> got = PlanMakeServiceImpl.validateSuggest(pythonClient.post(memberId, PlanAiFeature.SUGGEST, "/suggest", py), seeds);
					for (int i = 0; i < rows.size(); i++) {
						for (String k : List.of("reason", "tags", "steps")) rows.get(i).put(k, ((Map<?, ?>) got.get(i)).get(k));
					}
				} catch (Exception e) {
					// 글을 못 받으면 첫 사실을 이유로 쓴다 (제안은 그대로 둔다)
					System.out.println("[weak] 이유 글 실패: " + e.getMessage());
					for (int i = 0; i < rows.size(); i++) rows.get(i).put("reason", ((List<?>) seeds.get(i).get("facts")).get(0));
				}
				return rows;
			});
		} catch (Exception e) {
			System.out.println("[weak] 제안 실패: " + e.getMessage());
			return CompletableFuture.completedFuture(new ArrayList<>());
		}
	}

	/** 과목 하나의 단원 집계 (약점 분석과 같은 쿼리: 문항마다 처음 성공한 채점만). 쓸 단원만 순서대로 돌려준다 */
	List<Unit> units(Long memberId, String code, List<String> skip) {
		Map<String, Unit> byName = new LinkedHashMap<>();
		Set<Long> seen = new HashSet<>();
		for (Object[] row : gradingResultRepository.findWeaknessAnalysis(memberId, code)) {
			Long resultId = row[0] == null ? null : ((Number) row[0]).longValue();
			String name = row[3] == null ? "" : row[3].toString().trim();
			if (resultId == null || !seen.add(resultId) || name.isEmpty()) continue;
			Unit u = byName.computeIfAbsent(name, Unit::new);
			u.solved++;
			if (truthy(row[4])) {
				u.correct++;
				continue;
			}
			u.wrong++;
			if ("RESOLVED".equals(row[6] == null ? null : row[6].toString())) u.resolved++;
			if (row[7] != null && !row[7].toString().isBlank()) u.reasons.merge(row[7].toString().trim().toUpperCase(), 1, Integer::sum);
		}
		List<Unit> out = new ArrayList<>();
		for (Unit u : byName.values()) {
			if (u.wrong == 0 || u.wrong <= u.resolved) continue;            // 틀린 문제가 없거나 다 해결했다
			if (skip.stream().anyMatch(t -> PlanMakeServiceImpl.sameUnit(t, u.name))) continue;
			out.add(u);
		}
		out.sort(Comparator.<Unit>comparingInt(u -> u.strong() ? 0 : 1)
				.thenComparingDouble(Unit::accuracy)
				.thenComparingInt(u -> -u.wrong)
				.thenComparingInt(u -> -u.solved)
				.thenComparing(u -> u.name));
		return out;
	}

	/** 단원마다 제안 재료(seeds)와 제안 줄(rows)을 같은 순서로 더한다 */
	static void add(String code, List<Unit> units, long days, List<Map<String, Object>> seeds, List<Map<String, Object>> rows) {
		int rec = (int) Math.max(1, Math.min(MAX_RECOMMEND, days / REC_PER_DAYS));
		int n = 0;
		for (Unit u : units.subList(0, Math.min(units.size(), rec + EXTRA_OFFER))) {
			int open = u.wrong - u.resolved;
			List<String> facts = new ArrayList<>();
			facts.add("문제풀이에서 이 단원 " + u.solved + "문제 중 " + u.wrong + "문제를 틀렸어요");   // 글 만들기에 실패하면 이 문장이 이유가 된다
			facts.add("아직 다시 풀지 않은 오답 " + open + "문제");
			String reason = u.topReason();
			if (reason != null) facts.add("가장 많이 틀린 원인: " + reason);
			if (!u.strong()) facts.add("푼 문제가 적어서 이 단원을 더 풀어 보며 확인해야 함");
			List<String> tagFacts = new ArrayList<>();
			tagFacts.add("오답 " + u.wrong + "문제");
			tagFacts.add("정답률 " + Math.round(u.accuracy()) + "%");
			if (reason != null) tagFacts.add(reason);

			String seedId = "W-" + code + "-" + (++n);
			Map<String, Object> seed = new HashMap<>();
			seed.put("seedId", seedId);
			seed.put("subject", code);
			seed.put("topic", u.name);
			seed.put("facts", facts);
			seed.put("tagFacts", tagFacts);
			seed.put("wrongCount", u.wrong);

			Map<String, Object> row = new LinkedHashMap<>();
			row.put("seedId", seedId);
			row.put("subject", code);
			row.put("topic", u.name);
			row.put("title", u.name + PlanMakeServiceImpl.SUGGEST_TITLE_TAIL);
			row.put("originType", ORIGIN);
			row.put("recommended", n <= rec);
			seeds.add(seed);
			rows.add(row);
		}
	}

	private static boolean truthy(Object v) {
		if (v instanceof Boolean) return (Boolean) v;
		if (v instanceof Number) return ((Number) v).intValue() != 0;
		return v != null && ("1".equals(v.toString()) || "true".equalsIgnoreCase(v.toString()));
	}
}
