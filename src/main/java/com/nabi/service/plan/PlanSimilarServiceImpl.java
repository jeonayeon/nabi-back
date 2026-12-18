package com.nabi.service.plan;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.WrongNote;
import com.nabi.util.PythonClient;

/**
 * 정시 유사 문제 학습 제안 (오답노트 기반)
 *
 * 아직 해결하지 않은 오답노트(ACTIVE)를 단원별로 묶어, 그 문제들과 같은 유형·같은 함정의 새 문제를 푸는 제안을 만든다
 * - 오답노트는 문제풀이·레벨테스트·플랜 학습 어디서 생겼든 쓴다. 단원 이름이 없는 오답은 뺀다
 * - 순서: 남은 오답이 많은 단원 → 최근에 틀린 단원. 한 제안에 그 단원의 최근 오답 MAX_NOTES개까지
 * - 레벨테스트가 맡은 단원은 뺀다. 약점 제안과 같은 단원은 두고, 놓을 때 약점 제안 다음 날 뒤로 둔다(placeSuggestions)
 * - 고른 오답의 id는 plan_suggestion.concept에 { "wrongNoteIds": [...] }로 두고, 개념 카드를 만들 때 문제를 읽어 카드에 붙인다
 * 오답노트 테이블은 읽기만 한다. 실패하면 빈 목록이다
 */
@Service
public class PlanSimilarServiceImpl implements PlanSimilarService {

	static final String TITLE_TAIL = " 유사 문제";                // 제목: "{단원} 오답 n문제 유사 문제"
	private static final int MAX_NOTES = 3;                         // 한 제안에 담는 오답 수
	private static final int MAX_RECOMMEND = 2;                     // 과목마다 일정에 넣는 유사 문제 제안 상한
	private static final int REC_PER_DAYS = 10;                     // 일정에 넣는 제안 하나당 일수
	private static final int EXTRA_OFFER = 1;                       // 제안 칸에만 두는 개수
	private static final int PASSAGE_MAX = 700;                     // AI에 넘기는 지문 길이
	private static final ObjectMapper OM = new ObjectMapper();
	static final Map<String, String> REASON_LABEL = Map.of(
			"CONCEPT_ERROR", "개념 이해 부족",
			"CALCULATION_ERROR", "계산 실수",
			"CONDITION_MISSED", "문제 조건 누락",
			"ANSWER_MISMATCH", "풀이와 답이 다름",
			"INSUFFICIENT_EVIDENCE", "풀이 근거 부족",
			"INTERPRETATION_ERROR", "문제·지문 해석 실수",
			"BLANK", "답을 쓰지 않음");

	@PersistenceContext
	private EntityManager em;

	@Autowired
	private PythonClient pythonClient;

	/** 유사 문제 제안 만들기를 시작한다. DB는 여기서 읽고 AI(이유 글)는 뒤에서 부른다 */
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
				String end = PlanMakeServiceImpl.text(s.get("planEnd"));
				long days = end.isEmpty() ? REC_PER_DAYS : ChronoUnit.DAYS.between(today, LocalDate.parse(end)) + 1;
				add(code, groups(memberId, code, skip.getOrDefault(code, List.of())), days, seeds, rows);
			}
			if (seeds.isEmpty()) return CompletableFuture.completedFuture(rows);
			return CompletableFuture.supplyAsync(() -> {
				try {
					Map<String, Object> py = new HashMap<>();
					py.put("planType", "JEONGSI");
					py.put("suggestType", "유사 문제");
					py.put("seeds", seeds);
					List<?> got = PlanMakeServiceImpl.validateSuggest(pythonClient.post(memberId, PlanAiFeature.SUGGEST, "/suggest", py), seeds);
					for (int i = 0; i < rows.size(); i++) {
						for (String k : List.of("reason", "tags", "steps")) rows.get(i).put(k, ((Map<?, ?>) got.get(i)).get(k));
					}
				} catch (Exception e) {
					System.out.println("[similar] 이유 글 실패: " + e.getMessage());
					for (int i = 0; i < rows.size(); i++) rows.get(i).put("reason", ((List<?>) seeds.get(i).get("facts")).get(0));
				}
				return rows;
			});
		} catch (Exception e) {
			System.out.println("[similar] 제안 실패: " + e.getMessage());
			return CompletableFuture.completedFuture(new ArrayList<>());
		}
	}

	/** 과목의 남은 오답노트를 단원별로 묶는다. 묶음 안은 최근 순, 묶음은 오답 많은 순 → 최근 순 */
	private List<List<WrongNote>> groups(Long memberId, String code, List<String> skip) {
		List<WrongNote> notes = em.createQuery(
				"select w from WrongNote w where w.member.memberId = :m and w.subjectCode.subjectCode = :c and w.status = 'ACTIVE' "
						+ "order by w.createdAt desc, w.wrongNoteId desc", WrongNote.class)
				.setParameter("m", memberId).setParameter("c", code).getResultList();
		Map<String, List<WrongNote>> byUnit = new LinkedHashMap<>();             // 최근에 틀린 단원부터 들어간다
		for (WrongNote w : notes) {
			String unit = w.getUnitName() == null ? "" : w.getUnitName().trim();
			if (unit.isEmpty() || skip.stream().anyMatch(t -> PlanMakeServiceImpl.sameUnit(t, unit))) continue;
			byUnit.computeIfAbsent(unit, k -> new ArrayList<>()).add(w);
		}
		List<List<WrongNote>> out = new ArrayList<>(byUnit.values());
		out.sort((a, b) -> b.size() - a.size());                                  // 안정 정렬이라 같은 수면 최근 순이 남는다
		return out;
	}

	private static void add(String code, List<List<WrongNote>> groups, long days, List<Map<String, Object>> seeds, List<Map<String, Object>> rows) {
		int rec = (int) Math.max(1, Math.min(MAX_RECOMMEND, days / REC_PER_DAYS));
		int n = 0;
		for (List<WrongNote> all : groups.subList(0, Math.min(groups.size(), rec + EXTRA_OFFER))) {
			List<WrongNote> picked = all.subList(0, Math.min(all.size(), MAX_NOTES));
			String unit = picked.get(0).getUnitName().trim();
			Map<String, Integer> reasons = new LinkedHashMap<>();
			String analysis = null;
			List<Long> ids = new ArrayList<>();
			for (WrongNote w : picked) {
				ids.add(w.getWrongNoteId());
				String label = w.getReasonType() == null ? null : REASON_LABEL.get(w.getReasonType().trim().toUpperCase());
				if (label != null) reasons.merge(label, 1, Integer::sum);
				if (analysis == null && w.getErrorAnalysis() != null && !w.getErrorAnalysis().isBlank()) analysis = firstSentence(w.getErrorAnalysis());
			}
			String top = reasons.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);

			List<String> facts = new ArrayList<>();
			facts.add(all.size() > picked.size()   // 제목의 수(다시 볼 문제)와 다르게 읽히지 않게 둘을 나눠 쓴다
					? "오답노트에 남은 이 단원 오답 " + all.size() + "개 중 " + picked.size() + "개를 다시 풀어요"
					: "오답노트에 이 단원 오답이 " + all.size() + "개 남아 있어요");   // 글 만들기에 실패하면 이 문장이 이유가 된다
			facts.add("이번에 다시 볼 틀린 문제 " + picked.size() + "개");
			if (top != null) facts.add("틀린 원인: " + top);
			if (analysis != null) facts.add("오답 분석: " + analysis);
			List<String> tagFacts = new ArrayList<>();
			tagFacts.add("오답 " + picked.size() + "문제");
			if (top != null) tagFacts.add(top);
			tagFacts.add("같은 유형 다시");

			String seedId = "S-" + code + "-" + (++n);
			Map<String, Object> seed = new HashMap<>();
			seed.put("seedId", seedId);
			seed.put("subject", code);
			seed.put("topic", unit);
			seed.put("facts", facts);
			seed.put("tagFacts", tagFacts);
			seed.put("wrongCount", picked.size());

			Map<String, Object> row = new LinkedHashMap<>();
			row.put("seedId", seedId);
			row.put("subject", code);
			row.put("topic", unit);
			row.put("title", unit + " 오답 " + picked.size() + "문제" + TITLE_TAIL);
			row.put("originType", ORIGIN);
			row.put("recommended", n <= rec);
			row.put("wrongNoteIds", ids);
			seeds.add(seed);
			rows.add(row);
		}
	}

	private static String firstSentence(String s) {
		String t = s.trim();
		int dot = t.indexOf(". ");
		if (dot > 0) t = t.substring(0, dot + 1);
		return t.length() > 120 ? t.substring(0, 120) + "…" : t;
	}

	/**
	 * 개념 카드를 만들 때 쓸 틀린 문제들. 화면(카드의 sources)과 AI(sourceProblems)가 같이 쓴다.
	 * 지운 오답노트는 건너뛴다. ids가 없으면 빈 목록
	 */
	@Override
	public List<Map<String, Object>> sources(Object ids) {
		List<Map<String, Object>> out = new ArrayList<>();
		if (!(ids instanceof List)) return out;
		for (Object id : (List<?>) ids) {
			WrongNote w = em.find(WrongNote.class, ((Number) id).longValue());
			if (w == null) continue;
			try {
				Map<?, ?> snap = OM.readValue(w.getQuestionSnapshot(), Map.class);
				List<String> opts = new ArrayList<>();
				if (snap.get("choices") instanceof List) {
					for (Object c : (List<?>) snap.get("choices")) {
						opts.add(c instanceof Map ? PlanMakeServiceImpl.text(((Map<?, ?>) c).get("text")) : String.valueOf(c));
					}
				}
				String passage = PlanMakeServiceImpl.text(snap.get("passage"));
				if (passage.isEmpty()) passage = PlanMakeServiceImpl.text(snap.get("commonPassage"));
				Map<String, Object> one = new LinkedHashMap<>();
				one.put("wrongNoteId", w.getWrongNoteId());
				one.put("unitName", w.getUnitName());
				one.put("q", PlanMakeServiceImpl.text(snap.get("questionText")));
				one.put("passage", passage);
				one.put("opts", opts);
				one.put("studentPick", choiceText(w.getOriginalAnswer(), opts));
				one.put("ans", choiceText(w.getCorrectAnswer(), opts));
				one.put("trap", w.getReasonType() == null ? null : REASON_LABEL.get(w.getReasonType().trim().toUpperCase()));
				one.put("analysis", w.getErrorAnalysis());
				out.add(one);
			} catch (Exception e) {
				System.out.println("[similar] 오답노트 " + id + " 읽기 실패: " + e.getMessage());
			}
		}
		return out;
	}

	/** AI에 넘길 꼴: 지문은 줄인다 */
	static List<Map<String, Object>> forAi(List<Map<String, Object>> sources) {
		List<Map<String, Object>> out = new ArrayList<>();
		for (Map<String, Object> s : sources) {
			Map<String, Object> one = new LinkedHashMap<>(s);
			one.remove("wrongNoteId");
			String p = PlanMakeServiceImpl.text(one.get("passage"));
			if (p.length() > PASSAGE_MAX) one.put("passage", p.substring(0, PASSAGE_MAX) + "…");
			out.add(one);
		}
		return out;
	}

	/** "4" 같은 번호 답이면 "4번 · 선택지 글"로 바꾼다 */
	private static String choiceText(String answer, List<String> opts) {
		if (answer == null) return null;
		String a = answer.trim();
		if (a.matches("[1-9]") && Integer.parseInt(a) <= opts.size()) return a + "번 · " + opts.get(Integer.parseInt(a) - 1);
		return a;
	}
}
