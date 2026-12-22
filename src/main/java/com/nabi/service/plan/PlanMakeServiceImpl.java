package com.nabi.service.plan;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Collections;
import java.util.TreeSet;
import java.util.Collection;
import java.util.Comparator;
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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.auth.PrincipalDetails;
import com.nabi.entity.ExamSchedule;
import com.nabi.entity.Member;
import com.nabi.entity.MemberStudyPace;
import com.nabi.entity.Plan;
import com.nabi.entity.PlanSuggestion;
import com.nabi.entity.Study;
import com.nabi.entity.Subject;
import com.nabi.entity.SubjectLearningItem;
import com.nabi.entity.SubjectPlan;
import com.nabi.repository.PlanQueryRepository;
import com.nabi.repository.PlanRepository;
import com.nabi.repository.PlanSuggestionRepository;
import com.nabi.repository.MemberStudyPaceRepository;
import com.nabi.repository.StudyRepository;
import com.nabi.repository.SubjectLearningItemRepository;
import com.nabi.service.leveltest.LevelTestPlanLinkService;
import com.nabi.repository.SubjectPlanRepository;
import com.nabi.util.PythonClient;

@Service
public class PlanMakeServiceImpl implements PlanMakeService {

	@Autowired
	private PlanQueryRepository planQueryRepository;
	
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
	
	// 레벨테스트 학습 제안 연동
	@Autowired
	private LevelTestPlanLinkService levelTestPlanLinkService;

	// 학생의 공부 속도 배율
	@Autowired
	private MemberStudyPaceRepository memberStudyPaceRepository;

	// 족보 제안
	@Autowired
	private PlanJokboService planJokboService;

	// 로드맵 목표 (확정 때 목표 학교 · 목표 등급 저장)
	@Autowired
	private PlanRoadmapService planRoadmapService;

	@Autowired
	private PlanWeakService planWeakService;

	@Autowired
	private PlanSimilarService planSimilarService;
 
	// 플랜 저장·제안 학습의 크레딧
	@Autowired
	private PlanCreditService planCreditService;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@PersistenceContext
	private EntityManager em;

	// 요청 하나 동안 같은 영속성 컨텍스트를 쓰므로(open-in-view), 다른 요청이 저장한 개념 카드는 DB에서 다시 읽어야 보인다
	private PlanSuggestion freshSuggest(Study study) {
		PlanSuggestion ps = study.getSourceSuggest();
		em.refresh(ps);
		return ps;
	}

	private static final ObjectMapper OM = new ObjectMapper();
 
	private static String json(Object o) throws Exception {
		return o == null ? null : OM.writeValueAsString(o);
	}
	
	@Override
	public List<Map<String, Object>> getExamList(Long id, String planType) throws Exception {
		return planQueryRepository.findExamSubjectScheduleList(id, checkPlanType(planType));
	}

	static final String SUGGEST_TITLE_TAIL = " 개념 + 점검";   // 제안 제목은 "{topic} 개념 + 점검"으로 만든다
	static final String JOKBO_TITLE_TAIL = " 족보 변형 연습";           // 족보 제안의 제목은 "{topic} 족보 변형 연습"
	private static final java.util.regex.Pattern SIMILAR_TITLE = java.util.regex.Pattern.compile("(.+) 오답 \\d+문제 유사 문제");   // 유사 문제 제안의 제목
	private static final int JOKBO_WAIT_SEC = 120;                     // 족보 제안을 기다리는 최대 시간. 넘으면 족보 없이 만든다
	private static final Map<String, String> SUGGEST_TYPE_NAME = Map.of("SCOPE", "범위 제안", "LEVEL_TEST", "레벨테스트", "JOKBO", "족보 연계", "WEAK", "약점 제안", "SIMILAR", "유사 문제");

	@Override
	public Map<String, Object> makeConcept(Long memberId, Long studyId) throws Exception {
		TransactionTemplate tx = new TransactionTemplate(transactionManager);
		// 카드는 PlanStudyService.startSet이 크레딧을 받고 만든다. 여기서는 저장된 카드만 보여 준다
		Map<String, Object> out = tx.execute(s -> {
			try {
				Study study = suggestStudyOf(memberId, studyId);
				if (freshSuggest(study).getConceptCreatedAt() == null) throw new IllegalStateException("개념 카드가 아직 없습니다: " + studyId);
				return conceptView(study, false);
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		});
		return out;
	}

	// 개념 화면용 응답 (트랜잭션 안에서 부른다)
	private Map<String, Object> conceptView(Study study, boolean created) throws Exception {
		Long studyId = study.getStudyId();
		String planType = study.getPlan().getPlanType();          // 내신·정시는 할 일의 플랜에서 읽는다
		PlanSuggestion ps = freshSuggest(study);
		String code = study.getSubjectPlan().getSubjectCode().getSubjectCode();

		Map<String, Object> out = new LinkedHashMap<>();
		out.put("studyId", studyId);
		out.put("planType", planType);                           // 화면이 테마와 뒤로 가기 주소를 고른다
		out.put("suggestId", ps.getSuggestId());
		out.put("subject", code);
		out.put("area", areaName(code, planType));
		out.put("title", study.getTitle());
		out.put("originType", ps.getOriginType());
		out.put("studyDate", study.getStudyDate());
		out.put("reason", study.getReason());
		Map<String, Object> cardOut = OM.readValue(ps.getConcept(), Map.class);
		cardOut.remove("plan");                                   // 문제 설계는 화면에 안 보낸다
		out.put("concept", cardOut);
		out.put("created", created);
		// [끝난 플랜] 문제를 풀 수 있는지: 진행 중이거나, 끝났어도 이미 만든 문제가 있으면 (끝난 플랜은 새 문제를 만들지 않는다)
		out.put("canPractice", "ACTIVE".equals(study.getPlan().getStatus())
				|| em.createQuery("select count(p) from StudyProblem p where p.study.studyId = :sid and p.origin = 'EXAMPLE'", Long.class)
						.setParameter("sid", studyId).getSingleResult() > 0);
		return out;
	}

	@Override
	public boolean prepareConcept(Long studyId) throws Exception {
		return ensureConcept(studyId);
	}

	// 같은 제안의 개념 카드를 동시에 두 번 만들지 않게 (화면이 두 번 부르는 경우: StrictMode, 새로고침). 키는 suggestId
	private static final Map<Long, CompletableFuture<Void>> CONCEPT_GENERATING = new ConcurrentHashMap<>();

	// 개념 카드가 없으면 AI로 만들어 plan_suggestion.concept에 저장한다. 새로 만들었으면 true
	// 크레딧은 부르는 쪽(PlanStudyServiceImpl.startSet)이 세트로 받는다. 여기서는 받지 않는다
	// 트랜잭션 밖에서 부른다: AI 호출(약 10초) 동안 DB 연결을 잡지 않고, 저장은 짧게 바로 커밋해 기다리던 요청이 읽게 한다
	private boolean ensureConcept(Long studyId) throws Exception {
		TransactionTemplate tx = new TransactionTemplate(transactionManager);
		Map<String, Object> py = tx.execute(s -> {
			Study study = suggestStudy(studyId);
			PlanSuggestion ps = freshSuggest(study);
			if (ps.getConceptCreatedAt() != null) return null;
			// [끝난 플랜] 이미 만든 개념은 볼 수 있지만, 끝난 플랜에서 AI로 새로 만들지는 않는다
			if (!"ACTIVE".equals(study.getPlan().getStatus())) throw new IllegalArgumentException("끝난 플랜이라 새로 학습할 수 없어요");
			String planType = study.getPlan().getPlanType();
			String code = study.getSubjectPlan().getSubjectCode().getSubjectCode();
			Member m = study.getPlan().getMember();
			Map<String, Object> body = new HashMap<>();
			body.put("grade", gradeText(m.getSchoolLevel(), m.getGrade()));
			body.put("subject", code);
			body.put("topic", topicOf(ps));
			body.put("area", areaName(code, planType));
			body.put("planType", planType);
			body.put("suggestType", SUGGEST_TYPE_NAME.getOrDefault(ps.getOriginType(), "범위 제안"));
			body.put("reason", ps.getReason());
			body.put("jokboKinds", jokboKindsOf(ps));
			body.put("trapNames", null);                          // 함정 이름은 AI가 정한다 (유사 문제는 틀린 문제를 보고 정한다)
			if (PlanSimilarService.ORIGIN.equals(ps.getOriginType()) && ps.getConcept() != null) {
				List<Map<String, Object>> sources = planSimilarService.sources(conceptKey(ps, "wrongNoteIds"));
				body.put("sourceProblems", PlanSimilarServiceImpl.forAi(sources));
				body.put("_sources", sources);                      // 카드에 붙여 저장한다 (Python에는 안 보낸다)
			}
			body.put("hasPassage", !"MATH".equals(code));
			body.put("_suggestId", ps.getSuggestId());
			return body;
		});
		if (py == null) return false;
		Long suggestId = (Long) py.remove("_suggestId");
		CompletableFuture<Void> mine = new CompletableFuture<>();
		CompletableFuture<Void> running = CONCEPT_GENERATING.putIfAbsent(suggestId, mine);
		if (running != null) {                                    // 다른 요청이 만드는 중: 끝날 때까지 기다린다
			try {
				running.get(2, TimeUnit.MINUTES);
			} catch (java.util.concurrent.ExecutionException e) {  // 크레딧 부족을 그대로 알리려고 원래 예외를 꺼낸다
				throw e.getCause() instanceof Exception ? (Exception) e.getCause() : e;
			}
			return false;
		}
		try {
			// 차례를 얻기 직전에 다른 요청이 만들었으면 다시 만들지 않는다
			boolean made = Boolean.TRUE.equals(tx.execute(s -> freshSuggest(suggestStudy(studyId)).getConceptCreatedAt() != null));
			if (made) {
				mine.complete(null);
				return false;
			}
			long t1 = System.currentTimeMillis();
			Object sources = py.remove("_sources");
			Map<String, Object> res = pythonClient.post(PlanAiFeature.STUDY, "/concept", py);
			Map<String, Object> cardMap = (Map<String, Object>) res.get("concept");
			if (sources != null) cardMap.put("sources", sources);    // 유사 문제: 틀린 문제 (화면과 문제 만들기가 쓴다)
			String card = json(cardMap);
			boolean saved = Boolean.TRUE.equals(tx.execute(s -> {
				PlanSuggestion ps = freshSuggest(suggestStudy(studyId));
				if (ps.getConceptCreatedAt() != null) return false;   // 그사이 다른 곳에서 저장했으면 덮어쓰지 않는다
				ps.setConcept(card);
				ps.setConceptCreatedAt(java.time.LocalDateTime.now());
				planSuggestionRepository.save(ps);
				return true;
			}));
			System.out.println("[concept] study " + studyId + " 생성 python " + (System.currentTimeMillis() - t1)
					+ "ms, usage " + res.get("usage"));
			mine.complete(null);
			return saved;
		} catch (Exception e) {
			mine.completeExceptionally(e);
			throw e;
		} finally {
			CONCEPT_GENERATING.remove(suggestId);
		}
	}

	// 제안 제목 "{topic} 개념 + 점검", "{topic} 족보 변형 연습"에서 topic만
	static String topicOf(PlanSuggestion ps) {
		java.util.regex.Matcher sim = SIMILAR_TITLE.matcher(ps.getTitle());
		if (sim.matches()) return sim.group(1).trim();             // "{topic} 오답 n문제 유사 문제"
		for (String tail : List.of(SUGGEST_TITLE_TAIL, JOKBO_TITLE_TAIL)) {
			if (ps.getTitle().endsWith(tail)) return ps.getTitle().substring(0, ps.getTitle().length() - tail.length()).trim();
		}
		return ps.getTitle();
	}

	// 카드를 만들기 전 concept 칸에 넣어 둔 값 하나 (유사 문제의 wrongNoteIds 등). 없거나 읽지 못하면 null
	private static Object conceptKey(PlanSuggestion ps, String key) {
		try {
			return ps.getConcept() == null ? null : OM.readValue(ps.getConcept(), Map.class).get(key);
		} catch (Exception e) {
			return null;
		}
	}

	// 족보 제안의 자주 나온 유형. 개념 카드를 만들기 전까지 concept 칸에 { "jokboKinds": [...] }로 넣어 둔다 (만들면 카드로 바뀐다)
	private static Object jokboKindsOf(PlanSuggestion ps) {
		if (!"JOKBO".equals(ps.getOriginType()) || ps.getConcept() == null) return null;
		try {
			return OM.readValue(ps.getConcept(), Map.class).get("jokboKinds");
		} catch (Exception e) {
			return null;
		}
	}

	// 화면·프롬프트에 쓰는 영역 이름: 수학 · 시험 범위 / 수학 · 약점
	static String areaName(String code, String planType) {
		return SUBJECT_NAME.get(code) + " · " + ("NAESIN".equals(planType) ? "시험 범위" : "약점");
	}

	// 로그인한 학생의 학습 제안 할 일만 돌려준다 (내신·정시 모두)
	private Study suggestStudyOf(Long memberId, Long studyId) {
		Study study = suggestStudy(studyId);
		if (!study.getPlan().getMember().getMemberId().equals(memberId)) {
			throw new IllegalArgumentException("볼 수 없는 할 일입니다: " + studyId);
		}
		return study;
	}

	// 학습 제안 할 일인지만 본다 (미리 만들기처럼 학생 요청이 없을 때)
	private Study suggestStudy(Long studyId) {
		Study study = studyRepository.findById(studyId)
				.orElseThrow(() -> new IllegalArgumentException("할 일이 없습니다: " + studyId));
		if (!"SUGGEST".equals(study.getCategory()) || study.getSourceSuggest() == null) {
			throw new IllegalArgumentException("학습 제안 할 일이 아닙니다: " + studyId);
		}
		return study;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> askConcept(Long memberId, Long studyId, String question, Object history) throws Exception {
		long t0 = System.currentTimeMillis();
		String q = question == null ? "" : question.trim();
		if (q.isEmpty() || q.length() > 200) throw new IllegalArgumentException("질문은 1~200자로 써 주세요");
		Study study = suggestStudyOf(memberId, studyId);
		PlanSuggestion ps = study.getSourceSuggest();
		if (ps.getConceptCreatedAt() == null) throw new IllegalArgumentException("개념 카드가 아직 없습니다: " + studyId);

		// 개념 카드에서 답에 필요한 칸만 넘긴다 (예시·질문 칩은 빼고)
		Map<String, Object> card = OM.readValue(ps.getConcept(), Map.class);
		Map<String, Object> brief = new LinkedHashMap<>();
		for (String k : List.of("title", "lead", "body", "steps", "traps")) brief.put(k, card.get(k));

		Member m = study.getPlan().getMember();
		Map<String, Object> py = new HashMap<>();
		py.put("grade", gradeText(m.getSchoolLevel(), m.getGrade()));
		py.put("scope", "CONCEPT");
		py.put("revealAnswer", false);
		py.put("conceptBrief", brief);
		py.put("question", q);
		py.put("history", askHistory(history));
		Map<String, Object> res = pythonClient.post(PlanAiFeature.STUDY, "/studyAsk", py);

		Map<String, Object> out = new LinkedHashMap<>();
		out.put("kind", res.get("kind"));
		out.put("answer", res.get("answer"));
		out.put("fallback", res.get("fallback"));
		System.out.println("[concept-ask] study " + studyId + " " + res.get("kind") + " "
				+ (System.currentTimeMillis() - t0) + "ms");
		return out;
	}

	// AI 질문에 함께 보낼 이전 대화: 화면이 보낸 것 중 최근 4쌍, 질문 200자·답 400자까지만 (저장하지 않는다)
	static List<Map<String, Object>> askHistory(Object history) {
		List<Map<String, Object>> out = new ArrayList<>();
		if (!(history instanceof List)) return out;
		List<?> list = (List<?>) history;
		for (Object o : list.subList(Math.max(0, list.size() - 4), list.size())) {
			if (!(o instanceof Map)) continue;
			Map<?, ?> h = (Map<?, ?>) o;
			String q = h.get("q") == null ? "" : String.valueOf(h.get("q")).trim();
			String a = h.get("a") == null ? "" : String.valueOf(h.get("a")).trim();
			if (q.isEmpty() || a.isEmpty()) continue;
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("q", q.length() > 200 ? q.substring(0, 200) : q);
			one.put("a", a.length() > 400 ? a.substring(0, 400) : a);
			out.add(one);
		}
		return out;
	}

	// 아직 형식은 미정 팀원이 어떻게 넣을지 보고 변경
	static String gradeText(String schoolLevel, Integer grade) {
		String level = "MIDDLE".equals(schoolLevel) ? "중" : "고";
		return level + (grade == null ? 1 : grade);
	}

	@Override
	public Map<String, Object> fill(Map<String, Object> data, String planType) throws Exception {
	    Map<String, Object> body = new HashMap<>();
	    body.put("planType", checkPlanType(planType));
	    body.put("subjects", List.of("KOREAN", "ENGLISH", "MATH"));
	    body.put("fallbackSubject", data.get("fallbackSubject"));
	    body.put("text", data.get("text"));
	    
	    List<String> selected = (List<String>) data.get("selectedSubjects");


	    Map<String, Object> result = pythonClient.post(PlanAiFeature.INPUT, "/fill", body);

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
	    return pythonClient.post(PlanAiFeature.INPUT, "/TocPhoto", body);
	}

	@Override
	public Map<String, Object> interpret(Map<String, Object> body, String planType) throws Exception {
		 checkPlanType(planType);
		 final Set<String> subjectCodes = Set.of("KOREAN", "ENGLISH", "MATH");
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
		    py.put("planType", planType);
		    py.put("today", body.get("today"));
		    py.put("planStart", body.get("planStart"));
		    py.put("planEnd", body.get("planEnd"));
		    py.put("subjects", subjects);

		    // ↓ fill 에서 파이썬을 부르는 줄을 그대로 복사하고 경로만 "/interpret" 로 바꾼다.
		    //    (예: return pythonClient.post(PlanAiFeature.INPUT, "/interpret", py);)
		    return pythonClient.post(PlanAiFeature.INPUT, "/interpret", py);
	}

	@Override
	public Map<String, Object> ratio(Map<String, Object> body) throws Exception {
		List<Map<String, Object>> subjects = (List<Map<String, Object>>) body.get("subjects");
	    int n = (subjects == null) ? 0 : subjects.size();
	    if (n < 2 || n > 3) throw new IllegalArgumentException("과목은 2~3개만 가능해요");

	    int min = (n == 3) ? 15 : 20;
	    int max = (n == 3) ? 40 : 60;

	    Map<String, Object> payload = new HashMap<>(body);   // 프런트 값 복사 후 서버 값 덮어쓰기
	    payload.put("minPct", min);
	    payload.put("maxPct", max);
	    payload.put("pinned", List.of());
	    payload.put("wishes", List.of());
	    payload.put("weeklyMinutes", null);

        try {
            Map<String, Object> res = pythonClient.post(PlanAiFeature.INPUT, "/ratio", payload);   // ← interpret의 호출부 참고
            validateRatio(res, subjects, min, max);
            return res;
        } catch (Exception e) {
        	e.printStackTrace();
        	throw new IllegalStateException("비율 제안 실패", e);
        }
	    
	}
	
	// 2단계 [다음]: 과목별로 범위를 다 하는 데 필요한 시간(대략)을 AI에게 받는다. 3단계에서 고른 시간과 비교해 모자라면 안내만 한다
	@Override
	public Map<String, Object> needTime(Map<String, Object> body, String planType) throws Exception {
		List<Map<String, Object>> subjects = (List<Map<String, Object>>) body.get("subjects");
		if (subjects == null || subjects.isEmpty() || subjects.size() > 3) throw new IllegalArgumentException("과목은 1~3개만 가능해요");
		Map<String, Object> payload = new HashMap<>();
		payload.put("planType", checkPlanType(planType));
		payload.put("subjects", subjects);
		return pythonClient.post(PlanAiFeature.INPUT, "/needTime", payload);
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
	public Map<String, Object> plan(Map<String, Object> body, String planType) throws Exception {
		checkPlanType(planType);
		final Set<String> subjectCodes = Set.of("KOREAN", "ENGLISH", "MATH");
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
				one.put("toc", planToc(it.get("toc")));   // 진도를 단원 이름으로 적었을 때 쪽수를 찾게 목차도 넘긴다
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

		// 3) 구간은 코드가 정한다 (정시는 기간이 길어서 4주씩 묶는다)
		List<Map<String, Object>> sections = "JEONGSI".equals(planType) ? buildJeongsiSections(start, end) : buildPlanSections(start, end);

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
			py.put("planType", planType);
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

			result = new HashMap<>(pythonClient.post(PlanAiFeature.MAKE, "/plan", py));   // 파이썬이 한 번 더 시도하니 여기서는 한 번만 부른다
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

	private static final int JEONGSI_WEEKS_PER_SECTION = 4;   // 정시 일반 구간 하나에 묶는 주 수 (임시)
	private static final int JEONGSI_LONG_DAYS = 28;          // 이보다 짧은 정시 플랜은 내신 구간 규칙을 그대로 쓴다 (임시)

	/** 정시 구간 나누기 (임시 규칙): 28일 이상이면 마지막 7일은 FINAL_CHECK, 나머지는 월~일 주를 4개씩 묶는다. 마지막 묶음이 7일 이하면 앞 묶음에 합친다 */
	private static List<Map<String, Object>> buildJeongsiSections(LocalDate start, LocalDate end) {
		int n = (int) ChronoUnit.DAYS.between(start, end) + 1;
		if (n < JEONGSI_LONG_DAYS) {
			return buildPlanSections(start, end);
		}
		LocalDate normalEnd = end.minusDays(7);

		List<LocalDate[]> chunks = new ArrayList<>();
		LocalDate cs = start;
		while (!cs.isAfter(normalEnd)) {
			LocalDate last = cs.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).plusWeeks(JEONGSI_WEEKS_PER_SECTION - 1);
			LocalDate ce = last.isAfter(normalEnd) ? normalEnd : last;
			chunks.add(new LocalDate[] { cs, ce });
			cs = ce.plusDays(1);
		}
		if (chunks.size() > 1) {
			LocalDate[] last = chunks.get(chunks.size() - 1);
			if (ChronoUnit.DAYS.between(last[0], last[1]) + 1 <= 7) {
				chunks.remove(chunks.size() - 1);
				chunks.get(chunks.size() - 1)[1] = last[1];
			}
		}

		List<Map<String, Object>> sections = new ArrayList<>();
		for (LocalDate[] c : chunks) {
			sections.add(planSection(sections.size() + 1, c[0], c[1], "NORMAL"));
		}
		sections.add(planSection(sections.size() + 1, normalEnd.plusDays(1), end, "FINAL_CHECK"));
		return sections;
	}

	private static final int MAX_PLAN_NAME = 200;   // plan.name VARCHAR(200)

	/** 종류별로 저장하는 반영 데이터 키. 팀원 데이터 형식이 정해지기 전이라 반영/미반영만 저장한다 */
	// 로드맵 목표 값(목표 학교 · 목표 등급)은 여기 말고 plan.roadmap_id · grade_target, subject_plan.target_grade에 저장한다 (PlanRoadmapService)
	// 목표 등급은 1단계에서 받은 지금·목표 등급을 비율 제안(/ratio) 입력에 넣는다. TODO 약점을 AI 요청에 넣는 방법은 정의서가 나오면 정한다
	private static final Map<String, List<String>> APPLIED_KEYS = Map.of(
	        "NAESIN", List.of("roadmap", "jokbo", "goalGrade", "levelTest"),
	        "JEONGSI", List.of("roadmap", "weakness", "goalGrade", "levelTest"));

	/** 정해진 키만 true/false로 남기고 나머지는 버린다. 값이 없는 옛 요청은 null(저장 안 함) */
	private static String appliedDataOf(Object raw, String planType) throws Exception {
		if (!(raw instanceof Map)) return null;
		Map<?, ?> m = (Map<?, ?>) raw;
		Map<String, Boolean> out = new LinkedHashMap<>();
		for (String k : APPLIED_KEYS.get(planType)) {
			out.put(k, Boolean.TRUE.equals(m.get(k)));
		}
		return json(out);
	}

	/** 플랜 종류 검사 (NAESIN, JEONGSI만) */
	private static String checkPlanType(String planType) {
		if (!"NAESIN".equals(planType) && !"JEONGSI".equals(planType)) {
			throw new IllegalArgumentException("플랜 타입이 올바르지 않습니다: " + planType);
		}
		return planType;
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
	public Map<String, Object> labelItems(Map<String, Object> body, String planType) throws Exception {
		checkPlanType(planType);
		String subject = String.valueOf(body.get("subject"));
		if (!Set.of("KOREAN", "ENGLISH", "MATH").contains(subject)) {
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
		py.put("planType", planType);
		py.put("subject", subject);
		py.put("items", items);

		Map<String, Object> res = pythonClient.post(PlanAiFeature.MAKE, "/label", py);   // 실패해도 파이썬이 대체값을 주므로 한 번만 부른다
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
	
	private static final Map<String, String> SUBJECT_NAME = Map.of("KOREAN", "국어", "ENGLISH", "영어", "MATH", "수학");

	static String text(Object o) {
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

	// 제안 개수 기준 (모두 임시값. 정해지면 바꾼다)
	private static final int REC_PER_DAYS = 7;       // 추천(일정에 넣는 제안) 하나당 일수
	private static final int MAX_RECOMMEND = 4;      // 과목당 추천 상한
	private static final int EXTRA_OFFER = 2;        // 추천 말고 제안 칸에만 두는 개수 상한
	private static final int DEFAULT_LECTURE_MINUTES = 30;   // 인강 요일만 있고 분이 없을 때 쓰는 분 (임시)

	// 단원·과뿐 아니라 강, 회(1회독은 빼고), 일째·일차도 목차 번호로 본다
	private static final Pattern UNIT_AFTER = Pattern.compile("(\\d{1,3})\\s*(?:(?:단원|과(?!목)|강|회(?!독)|일째|일차)\\s*)?(?:[~\\-]\\s*(\\d{1,3})\\s*)?(?:단원|과(?!목)|강|회(?!독)|일째|일차|[Ll]esson|[Uu]nit)");
	private static final Pattern UNIT_BEFORE = Pattern.compile("(?:[Ll]esson|[Uu]nit|[Dd][Aa][Yy]|[Cc][Hh][Aa][Pp][Tt][Ee][Rr])\\s*(\\d{1,3})(?:\\s*[~\\-]\\s*(?:(?:[Ll]esson|[Uu]nit|[Dd][Aa][Yy]|[Cc][Hh][Aa][Pp][Tt][Ee][Rr])\\s*)?(\\d{1,3}))?");
	private static final Pattern FIRST_NO = Pattern.compile("(\\d{1,3})");

	/**
	 * 범위 글이 "3~5단원", "2과", "Lesson 3~5"처럼 단원 단위의 숫자 범위 하나일 때 { 시작, 끝 }을 돌려준다.
	 * 쪽·회·강처럼 다른 단위이거나 범위가 여러 개이거나 읽을 수 없으면 null (그런 항목은 제안의 근거가 없다)
	 */
	static int[] unitRange(String scope) {
		if (scope.isEmpty() || scope.contains("쪽") || scope.toLowerCase().contains("p.")) return null;
		int found = 0;
		int[] r = null;
		for (Pattern pt : new Pattern[] { UNIT_AFTER, UNIT_BEFORE }) {
			Matcher m = pt.matcher(scope);
			while (m.find()) {
				found++;
				int a = Integer.parseInt(m.group(1));
				int b = m.group(2) == null ? a : Integer.parseInt(m.group(2));
				r = new int[] { Math.min(a, b), Math.max(a, b) };
			}
		}
		return found == 1 ? r : null;
	}

	/** 인강 한 번에 듣는 분. 비어 있으면 DEFAULT_LECTURE_MINUTES */
	private static int lectureMinutesOf(Map<String, Object> it) {
		int m = intOf(it.get("lectureMinutes"));
		return m > 0 ? m : DEFAULT_LECTURE_MINUTES;
	}

	/** 항목의 목차(toc.units)에서 level 1 줄(단원·강·회 같은 큰 단위)의 이름을 순서대로 모은다. level 2(중단원)는 뺀다. 목차가 없으면 빈 목록 */
	private static List<String> tocUnitNames(Object toc) {
		List<String> names = new ArrayList<>();
		if (!(toc instanceof Map) || !(((Map<?, ?>) toc).get("units") instanceof List)) return names;
		for (Object u : (List<?>) ((Map<?, ?>) toc).get("units")) {
			if (!(u instanceof Map)) continue;
			if (intOf(((Map<?, ?>) u).get("level")) == 2) continue;
			String n = text(((Map<?, ?>) u).get("name"));
			if (!n.isEmpty()) names.add(n);
		}
		return names;
	}

	/** 목차 줄 이름의 번호. "Ⅲ 부등식"→3, "CHAPTER 05 …"→5, "첫날 …"→1, 번호가 없으면 -1 */
	private static int unitNo(String name) {
		String n = name.trim();
		if (n.isEmpty()) return -1;
		if (n.startsWith("첫")) return 1;
		char c = n.charAt(0);
		if (c >= '\u2160' && c <= '\u216B') return c - '\u2160' + 1;   // Ⅰ~Ⅻ
		Matcher m = FIRST_NO.matcher(n);
		return m.find() ? Integer.parseInt(m.group(1)) : -1;
	}

	/** 범위 번호(r)에 드는 목차 줄 이름. 줄에 번호가 있으면 번호로 찾고(주간 복습처럼 빠진 날이 있어도 맞게), 없으면 n번째 줄로 찾는다 */
	static List<String> tocUnitsInRange(Object toc, int[] r) {
		List<String> out = new ArrayList<>();
		List<String> names = tocUnitNames(toc);
		if (r == null || names.isEmpty()) return out;
		boolean numbered = names.stream().anyMatch(n -> unitNo(n) > 0);
		for (int k = r[0]; k <= r[1]; k++) {
			if (numbered) {
				for (String n : names) if (unitNo(n) == k) { out.add(n); break; }   // 목차에 없는 번호는 건너뛴다
			} else if (k >= 1 && k <= names.size()) {
				out.add(names.get(k - 1));
			}
		}
		return out;
	}

	/**
	 * 범위 글에 든 목차 단원 이름. "1~2단원"처럼 단원 번호면 번호로 찾고,
	 * "p.10~110"처럼 쪽이면 목차의 시작 쪽으로 찾는다: 단원이 범위 안에서 시작하거나, 단원 쪽의 절반 이상이 범위에 들면 넣는다
	 */
	static List<String> unitsInScope(Object toc, String scope) {
		int[] r = unitRange(scope);
		if (r != null) return tocUnitsInRange(toc, r);
		List<String> out = new ArrayList<>();
		if (!(toc instanceof Map) || !(((Map<?, ?>) toc).get("units") instanceof List)) return out;
		List<int[]> pages = new ArrayList<>();
		Matcher pm = PAGE_RE.matcher(scope);
		while (pm.find()) {
			int g = pm.group(1) != null ? 1 : 3, a = Integer.parseInt(pm.group(g));
			pages.add(new int[] { a, pm.group(g + 1) == null ? a : Integer.parseInt(pm.group(g + 1)) });
		}
		if (pages.isEmpty()) return out;
		List<Map<?, ?>> rows = new ArrayList<>();
		for (Object o : (List<?>) ((Map<?, ?>) toc).get("units")) {
			if (o instanceof Map && !text(((Map<?, ?>) o).get("name")).isEmpty()) rows.add((Map<?, ?>) o);
		}
		for (int i = 0; i < rows.size(); i++) {
			if (intOf(rows.get(i).get("level")) == 2) continue;
			int from = startPage(rows, i);
			if (from == 0) continue;
			int next = i + 1;
			while (next < rows.size() && intOf(rows.get(next).get("level")) == 2) next++;
			int to = next < rows.size() ? endPage(from, startPage(rows, next)) : intOf(rows.get(i).get("to"));
			for (int[] p : pages) {
				int lo = Math.min(p[0], p[1]), hi = Math.max(p[0], p[1]);
				boolean startsIn = from >= lo && from <= hi;
				boolean mostly = to >= from && 2 * (Math.min(hi, to) - Math.max(lo, from) + 1) >= to - from + 1;
				if (startsIn || mostly) { out.add(text(rows.get(i).get("name"))); break; }
			}
		}
		return out;
	}

	/** 제안 제목과 AI 재료에 쓰는 단원 이름. 앞의 목차 번호("1.", "Ⅱ.", "3단원")를 뗀다. 떼고 남는 글이 없으면 그대로 */
	static String titleTopic(String unit) {
		String t = unit.trim().replaceFirst("^(?:[Ⅰ-Ⅻ]+|\\d{1,2})\\s*(?:단원\\s*[.)]?|[.)])\\s*", "").trim();
		return hasContent(t) ? t : unit.trim();
	}

	/** 목차에서 단원 하나(또는 이어진 단원 여러 개)의 소단원과 쪽 */
	static class UnitSpan {
		int from, to;                                              // 시작 쪽, 끝 쪽. 모르면 0
		List<String> subNames = new ArrayList<>();                 // 소단원(level 2) 이름. 단원이 여러 개면 비워 둔다
		List<Integer> subFroms = new ArrayList<>();                // 소단원의 시작 쪽. 모르면 0
	}

	/** 목차에서 u[0]~u[1]단원을 찾는다. 끝 쪽은 다음 단원의 시작 쪽 바로 앞으로 본다. 단원을 못 찾으면 null */
	static UnitSpan unitSpan(Object toc, int[] u) {
		List<String> first = tocUnitsInRange(toc, new int[] { u[0], u[0] }), last = tocUnitsInRange(toc, new int[] { u[1], u[1] });
		if (first.isEmpty() || last.isEmpty()) return null;
		List<Map<?, ?>> rows = new ArrayList<>();
		for (Object o : (List<?>) ((Map<?, ?>) toc).get("units")) {
			if (o instanceof Map && !text(((Map<?, ?>) o).get("name")).isEmpty()) rows.add((Map<?, ?>) o);
		}
		int a = unitRow(rows, first.get(0)), b = unitRow(rows, last.get(0));
		if (a < 0 || b < a) return null;
		int next = b + 1;
		while (next < rows.size() && intOf(rows.get(next).get("level")) == 2) next++;

		UnitSpan sp = new UnitSpan();
		sp.from = startPage(rows, a);
		sp.to = endPage(sp.from, next < rows.size() ? startPage(rows, next) : 0);
		if (sp.to == 0 && sp.from > 0) sp.to = Math.max(0, intOf(rows.get(b).get("to")));       // 마지막 단원은 사진에서 읽은 끝 쪽이 있을 때만 안다
		if (sp.to < sp.from) sp.to = 0;
		if (a == b) {
			for (int i = a + 1; i < next; i++) {
				sp.subNames.add(text(rows.get(i).get("name")));
				sp.subFroms.add(Math.max(0, intOf(rows.get(i).get("from"))));
			}
		}
		return sp;
	}

	private static int unitRow(List<Map<?, ?>> rows, String name) {
		for (int i = 0; i < rows.size(); i++) {
			if (intOf(rows.get(i).get("level")) != 2 && name.equals(text(rows.get(i).get("name")))) return i;
		}
		return -1;
	}

	private static final Pattern PAGE_RE = Pattern.compile("[pP]\\.\\s*(\\d{1,4})(?:\\s*[~\\-]\\s*(\\d{1,4}))?|(\\d{1,4})(?:\\s*[~\\-]\\s*(\\d{1,4}))?\\s*쪽");

	/** "p.39~46", "39~46쪽"처럼 쪽으로 적은 범위가 목차의 unit 단원 쪽과 겹치는지. 쪽으로 적지 않았거나 단원의 쪽을 모르면 false */
	private static boolean pagesTouch(Object toc, String range, String unit) {
		if (!(toc instanceof Map) || !(((Map<?, ?>) toc).get("units") instanceof List)) return false;
		List<Map<?, ?>> rows = new ArrayList<>();
		for (Object o : (List<?>) ((Map<?, ?>) toc).get("units")) {
			if (o instanceof Map && !text(((Map<?, ?>) o).get("name")).isEmpty()) rows.add((Map<?, ?>) o);
		}
		int at = unitRow(rows, unit), next = at + 1;
		int from = at < 0 ? 0 : startPage(rows, at);
		if (from == 0) return false;
		while (next < rows.size() && intOf(rows.get(next).get("level")) == 2) next++;
		int to = next < rows.size() ? endPage(from, startPage(rows, next)) : intOf(rows.get(at).get("to"));
		if (to <= 0) {
			if (next < rows.size()) return false;                  // 다음 단원의 쪽을 몰라 어디까지인지 알 수 없다
			to = Integer.MAX_VALUE;                                // 마지막 단원
		}
		Matcher m = PAGE_RE.matcher(range);
		while (m.find()) {
			int g = m.group(1) != null ? 1 : 3, a = Integer.parseInt(m.group(g));
			int b = m.group(g + 1) == null ? a : Integer.parseInt(m.group(g + 1));
			if (a <= to && b >= from) return true;
		}
		return false;
	}

	/** 단원 줄의 시작 쪽. 안 적혀 있으면 첫 소단원의 시작 쪽. 모르면 0 */
	private static int startPage(List<Map<?, ?>> rows, int i) {
		int p = intOf(rows.get(i).get("from"));
		if (p <= 0 && i + 1 < rows.size() && intOf(rows.get(i + 1).get("level")) == 2) p = intOf(rows.get(i + 1).get("from"));
		return Math.max(0, p);
	}

	/** 다음 줄의 시작 쪽으로 어림한 끝 쪽. 다음 쪽을 모르거나 쪽이 거꾸로면 0 */
	private static int endPage(int from, int nextFrom) {
		return from <= 0 || nextFrom < from ? 0 : Math.max(from, nextFrom - 1);
	}

	/** /plan에 넘길 목차: 이름, level, 시작 쪽만 */
	private static List<Map<String, Object>> planToc(Object toc) {
		if (!(toc instanceof Map) || !(((Map<?, ?>) toc).get("units") instanceof List)) return null;
		List<Map<String, Object>> out = new ArrayList<>();
		for (Object u : (List<?>) ((Map<?, ?>) toc).get("units")) {
			if (!(u instanceof Map)) continue;
			String n = text(((Map<?, ?>) u).get("name"));
			if (n.isEmpty()) continue;
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("name", n);
			one.put("level", intOf(((Map<?, ?>) u).get("level")) == 2 ? 2 : 1);
			Object from = ((Map<?, ?>) u).get("from");
			if (from != null) one.put("from", from);
			out.add(one);
		}
		return out.isEmpty() ? null : out;
	}

	// 단원 이름에서 번호와 순서를 나타내는 말. 이것을 빼고 남는 글자가 없으면 내용을 알 수 없는 이름이다
	private static final Pattern UNIT_NO_WORDS = Pattern.compile(
			"(?i)(?:lesson|unit|chapter|day|part|step|week|section)|제?\\s*\\d+\\s*(?:대단원|중단원|소단원|단원|과|강|회차|회|장|절|부|일째|일차|일|주차|주)?|첫날|첫째\\s*날|[\u2160-\u217F]");

	/** "1강", "Lesson 5", "3단원"처럼 번호뿐인 이름이면 false */
	static boolean hasContent(String unit) {
		return UNIT_NO_WORDS.matcher(unit).replaceAll("").codePoints().anyMatch(Character::isLetter);
	}

	/** 6번: 목차가 있는 단원마다 제안 재료를 만들어 파이썬에 한 번에 보낸다 (내신은 "범위 제안"만). 목차가 없으면 제안하지 않는다 */
	@Override
	public Map<String, Object> suggest(Map<String, Object> body, String planType) throws Exception {
		checkPlanType(planType);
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
			// 후보: 목차가 있고 범위가 단원 단위인 RANGE 항목만. 범위의 숫자로 목차 줄(단원 이름)을 고른다. 근거가 없으면 만들지 않는다
			List<String[]> cands = new ArrayList<>();                   // { itemKey, 단원 이름 }
			Set<String> seenUnit = new HashSet<>();
			for (Map<String, Object> it : items) {
				if (!"RANGE".equals(text(it.get("itemType")))) continue;
				for (String unit : unitsInScope(it.get("toc"), text(it.get("scopeText")))) {
					if (hasContent(unit) && seenUnit.add(unit)) cands.add(new String[] { text(it.get("itemKey")), unit });
				}
			}
			if (cands.isEmpty()) continue;

			// 추천 개수: 남은 기간 7일에 하나(1~MAX). 후보가 둘 이상이면 하나는 제안 칸에 남겨 고를 수 있게 한다
			LocalDate planEnd = text(s.get("planEnd")).isEmpty() ? null : LocalDate.parse(text(s.get("planEnd")));
			LocalDate from = today;
			if (!text(s.get("planStart")).isEmpty() && LocalDate.parse(text(s.get("planStart"))).isAfter(from)) from = LocalDate.parse(text(s.get("planStart")));
			long span = planEnd == null ? 0 : ChronoUnit.DAYS.between(from, planEnd) + 1;
			int rec = (int) Math.max(1, Math.min(MAX_RECOMMEND, span / REC_PER_DAYS));
			rec = Math.min(rec, cands.size() >= 2 ? cands.size() - 1 : 1);
			int total = Math.min(cands.size(), rec + EXTRA_OFFER);

			String examRaw = text(s.get("examDate"));
			long left = examRaw.isEmpty() ? 0 : ChronoUnit.DAYS.between(today, LocalDate.parse(examRaw));
			for (int n = 0; n < total; n++) {
				String unitName = cands.get(n)[1];
				List<String> facts = new ArrayList<>();
				List<String> tagFacts = new ArrayList<>();
				facts.add(SUBJECT_NAME.get(code) + " 시험 범위 단원: " + titleTopic(unitName));
				for (Map<String, Object> it : items) {                  // 이 단원이 든 교재와 시험 범위
					if (!cands.get(n)[0].equals(text(it.get("itemKey")))) continue;
					String scope = text(it.get("scopeText"));
					facts.add("교재: " + text(it.get("name")) + (scope.isEmpty() ? "" : " (범위 " + scope + ")"));
					break;
				}
				tagFacts.add("시험 범위");
				if (left > 0) {
					facts.add("시험까지 " + left + "일 남음");
					tagFacts.add("시험 " + left + "일 전");
				}

				String seedId = code + "-S" + (n + 1);
				Map<String, Object> seed = new HashMap<>();
				seed.put("seedId", seedId);
				seed.put("subject", code);
				seed.put("topic", titleTopic(unitName));
				seed.put("facts", facts);
				seed.put("tagFacts", tagFacts);
				seeds.add(seed);

				Map<String, Object> meta = new HashMap<>();
				meta.put("subject", code);
				meta.put("itemKey", cands.get(n)[0]);
				meta.put("topic", unitName);
				meta.put("recommended", n < rec);                      // true면 일정에 넣고, false면 제안 칸에만 둔다
				info.put(seedId, meta);
			}
		}

		Map<String, Object> result = new HashMap<>();
		if (seeds.isEmpty()) {                                       // 재료가 하나도 없으면 AI를 부르지 않는다
			result.put("suggestions", new ArrayList<>());
			result.put("fallback", false);
			return result;
		}

		Map<String, Object> py = new HashMap<>();
		py.put("planType", planType);
		py.put("suggestType", "범위 제안");
		py.put("seeds", seeds);
		Map<String, Object> res = pythonClient.post(PlanAiFeature.SUGGEST, "/suggest", py);  // 실패해도 파이썬이 대체값을 주므로 한 번만 부른다

		List<?> got = validateSuggest(res, seeds);
		List<Map<String, Object>> out = new ArrayList<>();
		Map<String, Integer> recLeft = new HashMap<>();               // 과목마다 일정에 넣을 추천 수. 빠진 단원의 자리는 다음 단원이 받는다
		for (Map<String, Object> meta : info.values()) {
			if (Boolean.TRUE.equals(meta.get("recommended"))) recLeft.merge(text(meta.get("subject")), 1, Integer::sum);
		}
		for (Object g : got) {
			Map<?, ?> one = (Map<?, ?>) g;
			if (Boolean.FALSE.equals(one.get("clear"))) continue;      // 이름만으로 무엇을 배우는지 알 수 없는 단원은 제안하지 않는다
			Map<String, Object> meta = info.get(one.get("seedId"));
			meta.put("recommended", recLeft.merge(text(meta.get("subject")), -1, Integer::sum) >= 0);
			Map<String, Object> row = new HashMap<>(meta);
			row.put("seedId", one.get("seedId"));
			row.put("title", titleTopic(String.valueOf(meta.get("topic"))) + SUGGEST_TITLE_TAIL);     // 제목은 코드가 만든다
			row.put("reason", one.get("reason"));
			row.put("tags", one.get("tags"));
			row.put("steps", one.get("steps"));                       // [{title, desc}] 오늘 이렇게 해요
			out.add(row);
		}
		result.put("suggestions", out);
		result.put("fallback", res.get("fallback"));
		return result;
	}

	static List<?> validateSuggest(Map<String, Object> res, List<Map<String, Object>> seeds) {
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

	static int intOf(Object o) {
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

		// 인강 요일만 적고 분을 안 적은 항목은 기본 분으로 잡고, 확인해 볼 점으로 알린다
		for (PlanSubject s : subjects) {
			for (Map<String, Object> it : s.items.values()) {
				if ("LECTURE".equals(text(it.get("itemType"))) && it.get("lectureDays") instanceof List
						&& !((List<?>) it.get("lectureDays")).isEmpty() && intOf(it.get("lectureMinutes")) <= 0) {
					addFact(facts, "LECTURE_TIME", SUBJECT_NAME.get(s.code) + " " + text(it.get("name"))
							+ ": 한 번에 들을 시간을 적지 않아 " + DEFAULT_LECTURE_MINUTES + "분으로 잡음");
				}
			}
		}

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
					if (!"LECTURE".equals(text(it.get("itemType")))) continue;
					if (!(it.get("lectureDays") instanceof List) || !((List<?>) it.get("lectureDays")).contains(wd)) continue;
					int min = lectureMinutesOf(it);                             // 분을 안 적었으면 기본값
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
	
	private static final Set<String> ISSUE_KINDS = Set.of("EXAM_SCHEDULE", "OFF_DAYS", "TIME_SHORT", "OVERLAP", "UNBOUGHT", "LECTURE_TIME");

	/** 5-B: 코드가 찾아 둔 확인할 점(kind, facts)을 카드 제목과 설명으로 바꾼다. body: { subjects: ["KOREAN", ...], issues: [{kind, facts}] } */
	@Override
	public Map<String, Object> describeIssues(Map<String, Object> body, String planType) throws Exception {
		checkPlanType(planType);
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
		py.put("planType", planType);
		py.put("subjects", subjectNames);
		py.put("issues", issues);
		Map<String, Object> res = pythonClient.post(PlanAiFeature.MAKE, "/issues", py);   // 실패해도 파이썬이 대체값을 주므로 한 번만 부른다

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
	public Map<String, Object> draft(Map<String, Object> body, String planType) throws Exception {
	    return draftInternal(body, null, planType);
	}	
	private Map<String, Object> draftInternal(Map<String, Object> body, Long memberId, String planType) throws Exception {
	    checkPlanType(planType);
		List<Map<String, Object>> subjects = new ArrayList<>();
		for (Object o : (List<?>) body.get("subjects")) subjects.add((Map<String, Object>) o);

		// 레벨테스트 제안을 먼저 읽는다. 레벨테스트가 맡은 단원은 족보 제안에서 뺀다
		List<Map<String, Object>> levelTestSuggestions = buildLevelTestSuggestions(body, memberId, planType);
		List<String> levelTestMath = new ArrayList<>();
		for (Map<String, Object> lt : levelTestSuggestions) {
			if (PlanJokboService.SUBJECT.equals(text(lt.get("subject")))) levelTestMath.add(text(lt.get("topic")));
		}
		CompletableFuture<PlanJokboService.Made> jokbo = planJokboService.start(body, memberId, planType, levelTestMath);
		// 정시 약점 제안. 레벨테스트가 맡은 단원은 뺀다
		Map<String, List<String>> levelTestTopics = new HashMap<>();
		for (Map<String, Object> lt : levelTestSuggestions) {
			levelTestTopics.computeIfAbsent(text(lt.get("subject")), k -> new ArrayList<>()).add(text(lt.get("topic")));
		}
		CompletableFuture<List<Map<String, Object>>> weak = planWeakService.start(body, memberId, planType, levelTestTopics);
		CompletableFuture<List<Map<String, Object>>> similar = planSimilarService.start(body, memberId, planType, levelTestTopics);

		// 1) 6번 범위 제안 (과목 전체를 한 번에, 내신만). 실패하면 빈 목록. 정시는 범위 제안을 쓰지 않는다
		Map<String, Object> suggestions = new LinkedHashMap<>();
		try {
			if ("NAESIN".equals(planType)) {
				Map<String, Object> req = new LinkedHashMap<>();
				req.put("today", body.get("today"));
				req.put("subjects", subjects);
				suggestions = suggest(req, planType);
			} else {
				suggestions.put("suggestions", new ArrayList<>());
				suggestions.put("fallback", false);
			}
		} catch (Exception e) {
			suggestions.put("suggestions", new ArrayList<>());
			suggestions.put("fallback", true);
		}
		
		// 레벨테스트 학습 제안 병합
		List<Map<String, Object>> mergedSuggestions =
		        new ArrayList<>();

		// 기존 학습 제안 유지
		if (suggestions.get("suggestions") instanceof List) {

		    for (Object obj : (List<?>) suggestions.get("suggestions")) {

		        if (!(obj instanceof Map)) {
		            continue;
		        }

		        Map<String, Object> item =
		                new LinkedHashMap<>((Map<String, Object>) obj);

		        item.putIfAbsent("originType", "SCOPE");

		        mergedSuggestions.add(item);
		    }
		}

		// 같은 과목의 같은 단원이면 레벨테스트 제안만 남긴다
		mergedSuggestions.removeIf(sg -> levelTestSuggestions.stream().anyMatch(lt ->
		        text(lt.get("subject")).equals(text(sg.get("subject")))
		                && sameUnit(text(lt.get("topic")), text(sg.get("topic")))));

		mergedSuggestions.addAll(levelTestSuggestions);

		suggestions = new LinkedHashMap<>(suggestions);
		suggestions.put("suggestions", mergedSuggestions);

		// 2) 5-A 이름 다듬기 (과목별). 실패하면 그 과목은 라벨 없이 간다 (allocateSlots가 항목 이름으로 대신함)
		Map<String, Object> labels = new LinkedHashMap<>();
		boolean labelFallback = labelSubjects(subjects, planType, body.get("labels"), labels);

		// 2-2) 족보 제안 추가. 범위 제안과는 같은 단원이어도 둘 다 둔다
		Map<String, Object> jokboResult;
		try {
			PlanJokboService.Made made = jokbo.get(JOKBO_WAIT_SEC, TimeUnit.SECONDS);
			mergedSuggestions.addAll(made.rows);
			jokboResult = made.info;
		} catch (Exception e) {
			System.out.println("[jokbo] 제안을 기다리다 그만둠: " + e);
			jokboResult = PlanJokboServiceImpl.notUsed("FAIL", 0).info;
		}

		// 2-3) 정시 약점 제안 추가
		try {
			mergedSuggestions.addAll(weak.get(JOKBO_WAIT_SEC, TimeUnit.SECONDS));
		} catch (Exception e) {
			System.out.println("[weak] 제안을 기다리다 그만둠: " + e);
		}
		try {
			mergedSuggestions.addAll(similar.get(JOKBO_WAIT_SEC, TimeUnit.SECONDS));
		} catch (Exception e) {
			System.out.println("[similar] 제안을 기다리다 그만둠: " + e);
		}

		// 3) 코드 배분 (날짜별 슬롯 + 확인할 점)
		Map<String, Object> alloc = new LinkedHashMap<>(body);
		alloc.put("labels", labels);
		alloc.put("suggestions", suggestions.get("suggestions"));   // 제안도 일정에 넣는다
		attachPace(memberId, subjects);
		Map<String, Object> result = allocateSlots(alloc);

		// 3-2) 할 일 설명: 내 학습 할 일의 이유·태그·단계를 "항목 × 구간" 묶음마다 만든다 (과목별 한 번). 실패한 과목은 비워 둔다
		boolean studyNoteFallback = attachStudyNotes(subjects, result, labels, planType, LocalDate.parse(text(body.get("today"))));
		fixExamDayTags(result, suggestions.get("suggestions"), subjects);
		attachSuggestionNotes(result, suggestions.get("suggestions"));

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
				Map<String, Object> res = describeIssues(req, planType);
				noteList = (List<?>) res.get("notes");
				noteFallback = Boolean.TRUE.equals(res.get("fallback"));
			} catch (Exception e) {
				noteFallback = true;
			}
		}

		result.put("notes", noteList);
		result.put("suggestions", suggestions.get("suggestions"));
		result.put("jokboResult", jokboResult);                    // 족보 반영 결과. 초안 화면의 안내에만 쓴다
		Map<String, Object> fb = new LinkedHashMap<>();
		fb.put("suggest", Boolean.TRUE.equals(suggestions.get("fallback")));
		fb.put("label", labelFallback);
		fb.put("issues", noteFallback);
		fb.put("studyNote", studyNoteFallback);
		result.put("fallback", fb);
		return result;
	}
	
	/**
	 * 과목별 플랜의 날짜별 할 일. 과목마다 정한 비율의 시간 안에서만 나눈다.
	 * 남는 시간을 다른 과목에 주는 것과 제안을 넣는 것은 초안(draft)에서 한다.
	 * body: draft와 같다. 반환: { days, labels }. labels는 초안을 만들 때 다시 보내면 이름을 다듬는 AI를 또 부르지 않는다
	 */
	@Override
	public Map<String, Object> planDays(Map<String, Object> body, String planType) throws Exception {
		checkPlanType(planType);
		if (!(body.get("subjects") instanceof List)) throw new IllegalArgumentException("과목이 없습니다");
		List<Map<String, Object>> subjects = new ArrayList<>();
		for (Object o : (List<?>) body.get("subjects")) subjects.add((Map<String, Object>) o);

		Map<String, Object> labels = new LinkedHashMap<>();
		labelSubjects(subjects, planType, body.get("labels"), labels);

		Map<String, Object> alloc = new LinkedHashMap<>(body);
		alloc.put("labels", labels);
		alloc.remove("suggestions");
		alloc.put("lend", false);
		attachPace(loginMemberId(), subjects);

		Map<String, Object> out = new LinkedHashMap<>();
		out.put("days", allocateSlots(alloc).get("days"));
		out.put("labels", labels);
		return out;
	}

	/**
	 * 5-A 이름 다듬기를 과목마다 동시에 부르고 결과를 labels(itemKey → { label, verb })에 담는다.
	 * given에 모든 항목의 이름이 이미 있는 과목은 그대로 쓴다. 실패한 과목은 비워 둔다 (할 일 제목에 항목 이름을 쓴다).
	 * 반환: 한 과목이라도 대체값이거나 실패했으면 true
	 */
	private boolean labelSubjects(List<Map<String, Object>> subjects, String planType, Object given, Map<String, Object> labels) {
		Map<?, ?> ready = given instanceof Map ? (Map<?, ?>) given : Map.of();
		List<CompletableFuture<Map<String, Object>>> calls = new ArrayList<>();
		boolean fallback = false;
		for (Map<String, Object> s : subjects) {
			List<Map<String, Object>> items = new ArrayList<>();
			boolean all = true;
			if (s.get("items") instanceof List) {
				for (Object o : (List<?>) s.get("items")) {
					Map<?, ?> it = (Map<?, ?>) o;
					Map<String, Object> one = new LinkedHashMap<>();
					one.put("itemKey", it.get("itemKey"));
					one.put("itemName", it.get("name"));
					one.put("itemType", it.get("itemType"));
					one.put("bookKind", it.get("bookKind"));
					one.put("note", it.get("note"));
					items.add(one);
					if (!(ready.get(text(it.get("itemKey"))) instanceof Map)) all = false;
				}
			}
			if (all) {                                          // 과목별 플랜에서 이미 다듬은 이름
				for (Map<String, Object> one : items) labels.put(text(one.get("itemKey")), ready.get(text(one.get("itemKey"))));
				continue;
			}
			Map<String, Object> req = new LinkedHashMap<>();
			req.put("subject", s.get("subject"));
			req.put("items", items);
			calls.add(CompletableFuture.supplyAsync(() -> {
				try {
					return labelItems(req, planType);
				} catch (Exception e) {
					return null;
				}
			}, PythonClient.withLogin()));   // AI 기록에 로그인한 회원을 남기려고 로그인 정보를 넘김
		}
		for (CompletableFuture<Map<String, Object>> call : calls) {
			Map<String, Object> res = call.join();
			if (res == null || !(res.get("items") instanceof List)) {
				fallback = true;
				continue;
			}
			if (Boolean.TRUE.equals(res.get("fallback"))) fallback = true;
			for (Object o : (List<?>) res.get("items")) {
				Map<?, ?> r = (Map<?, ?>) o;
				Map<String, Object> lv = new LinkedHashMap<>();
				lv.put("label", r.get("label"));
				lv.put("verb", r.get("verb"));
				labels.put(text(r.get("itemKey")), lv);
			}
		}
		return fallback;
	}

	/** 단원 이름이 같은지. "Ⅲ 부등식", "3단원 부등식", "부등식"처럼 앞 번호와 띄어쓰기만 다른 것은 같은 단원으로 본다 */
	static boolean sameUnit(String a, String b) {
		String x = unitTitle(a), y = unitTitle(b);
		return !x.isEmpty() && x.equals(y);
	}

	private static String unitTitle(String name) {
		return name.trim()
				.replaceFirst("^(?i)(?:(?:chapter|lesson|unit|day)\\s*)?(?:[\u2160-\u216B]+|\\d{1,3}(?:[.\\-]\\d{1,3})*)\\s*(?:단원|과(?!목)|강|장)?[.):]?\\s*", "")
				.replaceAll("\\s+", "");
	}

	/**
	 * 슬롯의 groupKey(과목|구간|항목)로 묶어 파이썬 /studyNote를 부르고, 결과(reason, reasonTags, steps)를 같은 묶음 슬롯에 모두 넣는다.
	 * 재료(facts)와 태그 후보(tagFacts)는 코드가 사실인 것만 만든다. 반환: 한 과목이라도 대체값이거나 실패했으면 true
	 */
	/** 제안 칸(seedId가 있는 슬롯)에 그 제안의 이유·태그·단계를 넣는다. 초안 화면에서도 보이게 하려는 것이고, AI는 다시 부르지 않는다 */
	@SuppressWarnings("unchecked")
	private static final Pattern EXAM_DAYS_TAG = Pattern.compile("^시험 \\d+일 전$");

	/**
	 * 제안의 "시험 N일 전" 태그는 제안을 만들 때(오늘 기준) 붙는다. 일정에 넣은 뒤 그 제안을 하는 날 기준으로 다시 센다.
	 * 일정에 못 넣은 제안(제안 칸)은 하는 날이 없으므로 이 태그를 뺀다. suggestions의 tags를 고친다.
	 */
	private static void fixExamDayTags(Map<String, Object> result, Object suggestions, List<Map<String, Object>> subjects) {
		if (!(suggestions instanceof List) || !(result.get("days") instanceof List)) return;
		Map<String, LocalDate> exams = new HashMap<>();
		for (Map<String, Object> s : subjects) {
			String raw = text(s.get("examDate"));
			if (!raw.isEmpty()) exams.put(text(s.get("subject")), LocalDate.parse(raw));
		}
		Map<String, LocalDate> firstDay = new HashMap<>();             // 제안 → 일정에 처음 들어간 날
		for (Map<String, Object> d : (List<Map<String, Object>>) result.get("days")) {
			if (!(d.get("slots") instanceof List)) continue;
			LocalDate day = LocalDate.parse(text(d.get("date")));
			for (Map<String, Object> slot : (List<Map<String, Object>>) d.get("slots")) {
				if (slot.get("seedId") != null) firstDay.merge(text(slot.get("seedId")), day, (x, y) -> x.isBefore(y) ? x : y);
			}
		}
		for (Object o : (List<?>) suggestions) {
			if (!(o instanceof Map) || !(((Map<?, ?>) o).get("tags") instanceof List)) continue;
			Map<String, Object> sg = (Map<String, Object>) o;
			LocalDate day = firstDay.get(text(sg.get("seedId")));
			LocalDate exam = exams.get(text(sg.get("subject")));
			long left = day == null || exam == null ? 0 : ChronoUnit.DAYS.between(day, exam);
			List<Object> tags = new ArrayList<>();
			for (Object t : (List<?>) sg.get("tags")) {
				if (t != null && EXAM_DAYS_TAG.matcher(String.valueOf(t)).matches()) {
					if (left > 0) tags.add("시험 " + left + "일 전");
				} else {
					tags.add(t);
				}
			}
			sg.put("tags", tags);
		}
	}

	private static void attachSuggestionNotes(Map<String, Object> result, Object suggestions) {
		if (!(suggestions instanceof List) || !(result.get("days") instanceof List)) return;
		Map<String, Map<?, ?>> bySeed = new HashMap<>();
		for (Object o : (List<?>) suggestions) {
			if (o instanceof Map) bySeed.put(text(((Map<?, ?>) o).get("seedId")), (Map<?, ?>) o);
		}
		for (Map<String, Object> d : (List<Map<String, Object>>) result.get("days")) {
			if (!(d.get("slots") instanceof List)) continue;
			for (Map<String, Object> slot : (List<Map<String, Object>>) d.get("slots")) {
				Map<?, ?> sg = slot.get("seedId") == null ? null : bySeed.get(text(slot.get("seedId")));
				if (sg == null) continue;
				slot.put("reason", sg.get("reason"));
				slot.put("reasonTags", sg.get("tags"));
				slot.put("steps", sg.get("steps"));
				
				// 학습 제안 출처 전달
				slot.put("originType", sg.get("originType"));

				// 레벨테스트 원본 정보 전달
				if ("LEVEL_TEST".equals(text(sg.get("originType")))) {

				    slot.put("originName", "레벨테스트");

				    slot.put(
				            "levelTestSessionId",
				            sg.get("levelTestSessionId")
				    );

				    slot.put(
				            "levelTestRecommendationNo",
				            sg.get("levelTestRecommendationNo")
				    );
				}
			}
		}
	}

	private static final int NOTE_DAYS_LEFT_MAX = 30;   // 구간 시작 때 시험이 이보다 멀면 남은 날을 재료·태그에 넣지 않는다
	private static final int NOTE_TIMEOUT_SEC = 60;     // 과목 하나의 /studyNote를 기다리는 최대 시간

	private boolean attachStudyNotes(List<Map<String, Object>> subjects, Map<String, Object> result, Map<String, Object> labels,
			String planType, LocalDate today) {
		boolean fallback = false;
		List<Map<String, Object>> days = (List<Map<String, Object>>) result.get("days");
		Map<String, CompletableFuture<Map<String, Object>>> calls = new LinkedHashMap<>();   // 과목 → /studyNote 호출
		for (Map<String, Object> s : subjects) {
			String code = text(s.get("subject"));
			String subjectName = SUBJECT_NAME.get(code);
			LocalDate exam = text(s.get("examDate")).isEmpty() ? null : LocalDate.parse(text(s.get("examDate")));
			Map<String, Map<String, Object>> itemOf = new HashMap<>();
			if (s.get("items") instanceof List) {
				for (Object o : (List<?>) s.get("items")) itemOf.put(text(((Map<?, ?>) o).get("itemKey")), (Map<String, Object>) o);
			}
			Map<Integer, Map<String, Object>> secOf = new HashMap<>();
			if (s.get("sections") instanceof List) {
				for (Object o : (List<?>) s.get("sections")) secOf.put(intOf(((Map<?, ?>) o).get("sectionNo")), (Map<String, Object>) o);
			}

			// 이 과목의 묶음과 날짜 수
			Map<String, Integer> dayCount = new LinkedHashMap<>();
			for (Map<String, Object> d : days) {
				if (!(d.get("slots") instanceof List)) continue;
				for (Map<String, Object> slot : (List<Map<String, Object>>) d.get("slots")) {
					if (code.equals(text(slot.get("subject"))) && slot.get("groupKey") != null) dayCount.merge(text(slot.get("groupKey")), 1, Integer::sum);
				}
			}
			if (dayCount.isEmpty()) continue;

			List<Map<String, Object>> groups = new ArrayList<>();
			for (Map.Entry<String, Integer> e : dayCount.entrySet()) {
				String[] k = e.getKey().split("\\|", 3);                 // 과목|구간 번호|항목 키
				Map<String, Object> sec = secOf.get(Integer.parseInt(k[1]));
				Map<String, Object> it = itemOf.get(k[2]);
				if (sec == null || it == null) continue;
				boolean check = "FINAL_CHECK".equals(text(sec.get("kind")));
				LocalDate a = LocalDate.parse(text(sec.get("startDate"))), b = LocalDate.parse(text(sec.get("endDate")));
				String period = a.getMonthValue() + "/" + a.getDayOfMonth() + "~" + b.getMonthValue() + "/" + b.getDayOfMonth();
				Map<String, Object> alloc = allocOf(sec, k[2]);
				String range = alloc == null ? "" : text(alloc.get("rangeText"));
				Object lv = labels.get(k[2]);
				String name = lv instanceof Map && !text(((Map<?, ?>) lv).get("label")).isEmpty() ? text(((Map<?, ?>) lv).get("label")) : text(it.get("name"));
				String verb = lv instanceof Map ? text(((Map<?, ?>) lv).get("verb")) : "";
				if (verb.isEmpty()) verb = "LECTURE".equals(text(it.get("itemType"))) ? "듣기" : "정리";
				String scope = text(it.get("scopeText"));
				if (scope.isEmpty()) scope = text(it.get("progressText"));
				boolean examRange = "NAESIN".equals(planType) && exam != null;
				boolean fixedLecture = isFixedLecture(it);

				List<String> facts = new ArrayList<>();
				facts.add((examRange ? subjectName + " 시험 범위: " : subjectName + " 이번 플랜 학습: ") + name + (scope.isEmpty() ? "" : " " + scope));
				if (check) {
					facts.add("시험 직전 점검 구간(" + period + ")이라 새 진도 없이 범위 전체를 복습해요");
				} else {
					facts.add("이 구간(" + period + ")에 " + (range.isEmpty() ? "" : range + "을 ") + e.getValue() + "일에 나눠 해요");
				}
				if (fixedLecture) facts.add("요일을 정해 듣는 인강이에요");
				facts.add("전체 " + secOf.size() + "구간 중 " + k[1] + "구간" + (k[1].equals("1") ? "(첫 구간)" : check ? "(마지막 구간)" : ""));
				String goal = text(sec.get("goal"));
				if (!goal.isEmpty()) facts.add("이 구간 목표: " + goal);
				long left = exam == null ? 0 : ChronoUnit.DAYS.between(a.isBefore(today) ? today : a, exam);
				if (left > NOTE_DAYS_LEFT_MAX) left = 0;                    // 시험이 아직 멀면(정시 첫 구간 등) 남은 날을 이유로 쓰지 않는다
				if (left > 0) facts.add("구간을 시작할 때 시험까지 " + left + "일 남음");

				List<String> tagFacts = new ArrayList<>();
				tagFacts.add(examRange ? "시험 범위" : "학습 진도");
				if (check) tagFacts.add("시험 직전 점검");
				if (fixedLecture) tagFacts.add("요일 고정 인강");
				if (left > 0) tagFacts.add("시험 " + left + "일 전");

				List<String> units = tocUnitsInRange(it.get("toc"), unitRange(range));

				Map<String, Object> section = new LinkedHashMap<>();
				section.put("no", intOf(sec.get("sectionNo")));
				section.put("kind", check ? "시험 직전 점검" : "진도");
				section.put("period", period);
				section.put("goal", goal.isEmpty() ? null : goal);
				Map<String, Object> g = new LinkedHashMap<>();
				g.put("groupId", e.getKey());
				g.put("itemName", name);
				g.put("verb", verb);
				g.put("itemType", it.get("itemType"));
				g.put("bookKind", it.get("bookKind"));
				g.put("section", section);
				g.put("rangeText", range.isEmpty() ? null : range);
				g.put("tocUnits", units);
				g.put("days", e.getValue());
				g.put("facts", facts);
				g.put("tagFacts", tagFacts);
				groups.add(g);
			}
			if (groups.isEmpty()) continue;
			Map<String, Object> py = new HashMap<>();
			py.put("planType", planType);
			py.put("subject", code);
			py.put("groups", groups);
			Long aiMember = PythonClient.currentMemberId();   // 다른 스레드에서는 로그인 정보를 못 읽어서 미리 꺼냄
			calls.put(code, CompletableFuture.supplyAsync(() -> pythonClient.post(aiMember, PlanAiFeature.MAKE, "/studyNote", py)));   // 과목별 호출은 동시에 보낸다
		}

		// 결과 받기: 실패한 과목은 비워 둔다
		Map<String, Map<?, ?>> noteOf = new HashMap<>();
		for (Map.Entry<String, CompletableFuture<Map<String, Object>>> c : calls.entrySet()) {
			try {
				Map<String, Object> res = c.getValue().get(NOTE_TIMEOUT_SEC, TimeUnit.SECONDS);
				if (Boolean.TRUE.equals(res.get("fallback"))) fallback = true;
				if (res.get("groups") instanceof List) {
					for (Object o : (List<?>) res.get("groups")) noteOf.put(text(((Map<?, ?>) o).get("groupId")), (Map<?, ?>) o);
				}
			} catch (Exception ex) {
				ex.printStackTrace();
				fallback = true;
			}
		}
		for (Map<String, Object> d : days) {
			if (!(d.get("slots") instanceof List)) continue;
			for (Map<String, Object> slot : (List<Map<String, Object>>) d.get("slots")) {
				Map<?, ?> n = slot.get("groupKey") == null ? null : noteOf.get(text(slot.get("groupKey")));
				if (n == null) continue;
				slot.put("reason", n.get("reason"));
				slot.put("reasonTags", n.get("tags"));
				slot.put("steps", n.get("steps"));
			}
		}
		return fallback;
	}

	 
		// ───────────────────── 코드 배분 2단계: 날짜별 과목 분 → 항목별 할 일(슬롯) ─────────────────────
		private static final Pattern SLICE_RE = Pattern.compile("^(\\D*?)(\\d+)\\s*[~\\-]\\s*(\\d+)(\\D*)$");
	 
		private static final int SUGGEST_MINUTES = 30;   // 제안 하나가 하루에 받는 분 (임시)
		private static final int SUGGEST_PER_DAY = 2;    // 하루에 자동으로 넣는 제안 수. 과목마다는 하루 1개
		private static final int SUGGEST_GAP_DAYS = 2;   // 같은 과목의 제안 사이에 두는 최소 일수
		private static final int SUGGEST_SHARE = 2;      // 과목의 남는 시간 중 1/2까지만 자동으로 채운다 (시험 전날은 따로 본다)
		private static final int REVIEW_SHARE = 3;       // 시험 직전 점검은 처음 공부하는 시간의 1/3로 잡는다 (임시)
		private static class Slot {
			String code, itemKey = "", kind, range = "";
			String piece;                    // null이면 범위를 자르지 않는 항목(구간 범위 문구를 그대로 쓴다)
			String pages;                    // 목차로 찾은 그날 할 쪽. "p.46~65". 모르면 null (제목에만 쓴다)
			String sub, subMore = "";        // 쪽을 모를 때 쓰는 소단원 이름과 그 뒤에 붙일 말(" 외 1개", " 1/2")
			int sectionNo, minutes;
			boolean shared;                  // 같은 범위를 여러 구간에 나눠 하는 항목. 범위를 자를 때 구간을 이어서 본다
			boolean fixed;                   // 요일 고정 인강
			String seedId, suggestTitle;      // 제안 칸이면 값이 있다
		}
	 
		private static boolean isFixedLecture(Map<String, Object> it) {
			return it != null && "LECTURE".equals(text(it.get("itemType")))     // 분이 비어 있어도 요일이 있으면 고정 인강으로 본다 (분은 lectureMinutesOf)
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
			s.shared = !fixed && shareOf(a) < 1;
			return s;
		}
	 
		/** 같은 범위를 여러 구간에 나눠 할 때 이 구간이 맡는 몫(0~1). 파이썬 /plan이 share로 넣는다. 없으면 1 */
		private static double shareOf(Map<?, ?> alloc) {
			Object v = alloc == null ? null : alloc.get("share");
			double d = v instanceof Number ? ((Number) v).doubleValue() : 1;
			return d > 0 && d < 1 ? d : 1;
		}
	 
		/** 구간 하나에서 항목의 범위를 하는 데 드는 분 (어림). 셀 수 없으면 0 */
		private static int allocMinutes(Map<?, ?> alloc, Map<String, Object> item) {
			int need = needMinutes(text(alloc.get("rangeText")), item);
			return need == 0 ? 0 : Math.max(1, (int) Math.round(need * shareOf(alloc)));
		}
	 
		private static String slotKey(Slot s) {
			return s.code + "|" + s.sectionNo + "|" + s.itemKey;
		}
	 
		private static final int SLOT_MIN = 15;          // 할 일 하나의 최소 분. 이보다 짧으면 다음 날로 모아서 준다 (임시)
		private static final int SLOT_STEP = 20;         // 하루 과목 시간 20분마다 할 일 하나까지 (임시)
	 
		/** 하루치 빈 시간: 고정 인강과 제안을 뺀 나머지 분 */
		private static class Room {
			LocalDate day;
			int minutes;
			List<Slot> slots;                // 그날 슬롯 목록 (여기에 더한다)
			boolean eve;                     // 이 과목 시험 전날. 그날 시간을 모두 이 과목 할 일로 채운다
		}
	 
		/** 구간 안에서 항목 하나의 배분 상태 */
		private static class Work {
			String key;
			int units;                       // 잘라 줄 수 있는 쪽·강·Day 수. 하루를 넘겨 하는 단원이나 자를 수 없는 범위는 0
			double need;                     // 이 구간 범위를 다 하는 데 드는 분 (어림)
			LocalDate until;                 // 끝낼 날. 없으면 null
			Set<String> days;                // 이 요일에만 한다 ("쎈은 주말에만"). 없으면 null (매일)
			LocalDate lastDay;               // 이 항목을 넣을 수 있는 마지막 날
			LocalDate bigDay;                // 그중 시간이 가장 많은 날 (같으면 뒤쪽)
			int window;                      // 오늘부터 lastDay까지 남은 시간
			double left;                     // 아직 몫으로 쌓지 않은 필요 시간
			double credit;                   // 받을 몫 중 아직 못 받은 분
			int count;                       // 지금까지 받은 날 수
	 
			/** 분량이 아주 적어 몫이 안 쌓이는 항목도 빠지지 않게, 시간이 가장 많은 날이나 마지막 날에는 꼭 넣는다 */
			boolean must(LocalDate day) {
				return count == 0 && (day.equals(bigDay) || day.equals(lastDay));
			}
		}
	 
		/** 인강이 아닌 항목의 하는 요일. 정리본이 lectureDays 칸에 넣는다. 없으면 null */
		private static Set<String> studyDaysOf(Map<String, Object> item) {
			if (item == null || "LECTURE".equals(text(item.get("itemType"))) || !(item.get("lectureDays") instanceof List)) return null;
			Set<String> days = new HashSet<>();
			for (Object d : (List<?>) item.get("lectureDays")) days.add(String.valueOf(d));
			return days.isEmpty() ? null : days;
		}

		/** 그날이 항목을 하지 않는 요일인지 */
		private static boolean offDay(Work w, Room r) {
			return w.days != null && !w.days.contains(WEEKDAY_KO[r.day.getDayOfWeek().getValue() - 1]);
		}

		/** 범위가 단원·과처럼 며칠에 걸쳐 하는 큰 단위인지 */
		private static boolean isBigUnit(String range) {
			return range.contains("단원") || Pattern.compile("\\d\\s*과(?!목)|lesson|unit|chapter", Pattern.CASE_INSENSITIVE).matcher(range).find();
		}
	 
		/** 범위를 다 하는 데 드는 분 (어림). 숫자가 없어 셀 수 없으면 0. 파이썬 NEED_MINUTES와 같은 값이고, 문제집 단원만 문제 수가 많아 더 크게 잡는다 */
		static int needMinutes(String range, Map<String, Object> item) {
			int amount = scopeAmount(range);
			if (amount == 0) return 0;
			String lower = range.toLowerCase();
			boolean workbook = item != null && "문제집".equals(text(item.get("bookKind")));
			int per;
			if (isBigUnit(range)) per = workbook ? 300 : 120;
			else if (lower.contains("day")) per = 30;
			else if (range.contains("강")) per = 50;
			else if (range.contains("회")) per = 100;
			else if (range.contains("장")) per = 20;
			else per = item == null || workbook || "프린트".equals(text(item.get("bookKind"))) ? 15 : 6;   // 쪽
			return (int) Math.round(amount * per * paceOf(item));
		}

		/** 학생이 실제로 걸리는 시간의 배율. attachPace가 넣어 둔 값이고 없으면 1 */
		private static double paceOf(Map<String, Object> item) {
			Object f = item == null ? null : item.get("paceFactor");
			return f instanceof Number ? ((Number) f).doubleValue() : 1;
		}

		/** 배율의 종류. 문제집 · 프린트는 PROBLEM(문제 풀기), 나머지는 READ(읽기 · 정리) */
		static String paceKind(String bookKind) {
			return "문제집".equals(bookKind) || "프린트".equals(bookKind) ? "PROBLEM" : "READ";
		}

		/** 수정하기의 "시간이 안 맞아요"에서 저장한 배율을 교재마다 넣는다. 인강은 길이가 정해져 있어 넣지 않는다 */
		private void attachPace(Long memberId, List<Map<String, Object>> subjects) {
			Map<String, Double> factors = new HashMap<>();
			try {
				if (memberId != null) {
					for (MemberStudyPace p : memberStudyPaceRepository.findByMember_MemberId(memberId)) {
						factors.put(p.getSubjectCode() + "|" + p.getPaceKind(), p.getFactor().doubleValue());
					}
				}
			} catch (Exception e) {
				System.out.println("[pace] 배율을 읽지 못해 1배로 계산함: " + e.getMessage());   // 배율 때문에 플랜 만들기가 막히지 않게
			}
			for (Map<String, Object> s : subjects) {
				if (!(s.get("items") instanceof List)) continue;
				for (Map<String, Object> it : (List<Map<String, Object>>) s.get("items")) {
					it.remove("paceFactor");                 // 화면에서 온 값은 쓰지 않는다
					if ("LECTURE".equals(text(it.get("itemType")))) continue;
					Double f = factors.get(text(s.get("subject")) + "|" + paceKind(text(it.get("bookKind"))));
					if (f != null) it.put("paceFactor", f);
				}
			}
		}

		/** 로그인한 회원 id. 로그인하지 않았으면 null */
		private static Long loginMemberId() {
			Authentication auth = SecurityContextHolder.getContext().getAuthentication();
			return auth != null && auth.getPrincipal() instanceof PrincipalDetails
					? ((PrincipalDetails) auth.getPrincipal()).getMember().getMemberId() : null;
		}
	 
		/** 시험 직전 점검에서 항목 하나를 복습하는 데 드는 분 (어림). 일반 구간에서 공부한 분량의 1/REVIEW_SHARE. 셀 수 없는 범위가 있으면 0 */
		private static int reviewMinutes(String key, List<Map<String, Object>> sections, Map<String, Object> item) {
			int sum = 0;
			for (Map<String, Object> sec : sections) {
				if ("FINAL_CHECK".equals(text(sec.get("kind")))) continue;
				Map<String, Object> a = allocOf(sec, key);
				if (a == null) continue;
				int need = allocMinutes(a, item);
				if (need == 0) return 0;
				sum += need;
			}
			return sum == 0 ? 0 : Math.max(SLOT_MIN, sum / REVIEW_SHARE);
		}
	 
		/** "p.20~80"은 { 20, 80 }. 숫자 범위 하나가 아니면 null */
		private static int[] sliceRange(String range) {
			Matcher mt = SLICE_RE.matcher(range.trim());
			if (!mt.matches()) return null;
			int from = Integer.parseInt(mt.group(2)), to = Integer.parseInt(mt.group(3));
			return to < from ? null : new int[] { from, to };
		}
	 
		/**
		 * 구간 하나의 시간을 항목들에 나눈다. 하루 시간은 채워야 하는 양이 아니라 상한이다.
		 * - 할 분량(일반 구간은 needMinutes, 시험 직전 점검은 reviewMinutes)만큼만 주고 기간 전체에 고르게 편다. 안 쓴 시간은 남는 시간이 된다
		 * - 분량이 시간보다 많으면 시간을 다 쓰고, 분량에 비례해 나눈다
		 * - 끝낼 날이 있는 항목은 그날까지만 넣고 그만큼 촘촘하게 넣는다
		 * - 날마다 몫을 쌓아 두고 쪽·강·Day 하나를 할 만큼 쌓이면 준다. 5분짜리 할 일이 생기지 않게 한다
		 */
		/**
		 * 시험 전날 하루를 이 구간 항목들로 다 채운다. 남는 시간을 두지 않는다.
		 * 분량이 큰 항목부터 한 할 일이 SLOT_MIN 이상이 되게 고르고, 분량에 비례해 나눈다. 준 만큼 항목의 분량에서 뺀다
		 */
		private static void fillEve(String code, Map<String, Object> sec, Room room, List<Work> works) {
			List<Work> open = new ArrayList<>();
			for (Work w : works) if ((w.until == null || !room.day.isAfter(w.until)) && !offDay(w, room)) open.add(w);
			if (open.isEmpty()) {                                            // 그날 할 요일인 항목이 없으면 요일을 따지지 않는다
				for (Work w : works) if (w.until == null || !room.day.isAfter(w.until)) open.add(w);
			}
			if (open.isEmpty() || room.minutes <= 0) return;
			open.sort((x, y) -> Double.compare(y.need, x.need));
			List<Work> picked = open.subList(0, Math.max(1, Math.min(open.size(), room.minutes / SLOT_MIN)));
			Map<String, Integer> weights = new LinkedHashMap<>();
			for (Work w : works) {                                           // 항목 순서대로
				if (picked.contains(w)) weights.put(w.key, (int) Math.max(1, Math.round(w.need * 100)));
			}
			Map<String, Integer> share = splitByWeight(room.minutes, weights);
			for (Work w : works) {
				int m = share.getOrDefault(w.key, 0);
				if (m <= 0) continue;
				Slot s = newSlot(code, w.key, sec, false);
				s.minutes = m;
				room.slots.add(s);
				w.count++;
				w.need = Math.max(0, w.need - m);
			}
		}

		private static void fillSection(String code, Map<String, Object> sec, List<Room> rooms, Map<String, Map<String, Object>> items,
				List<Map<String, Object>> sections) {
			boolean check = "FINAL_CHECK".equals(text(sec.get("kind")));
			int roomSum = 0;
			for (Room r : rooms) roomSum += r.minutes;
			List<Work> works = new ArrayList<>();
			for (Object a : (List<?>) sec.get("allocations")) {
				String key = text(((Map<?, ?>) a).get("itemKey"));
				Map<String, Object> item = items.get(key);
				if (!check && isFixedLecture(item)) continue;
				Work w = new Work();
				w.key = key;
				String range = text(((Map<?, ?>) a).get("rangeText"));
				w.need = check ? reviewMinutes(key, sections, item) : allocMinutes((Map<?, ?>) a, item);
				int[] r = check ? null : sliceRange(range);              // 복습은 쪽·단원으로 자르지 않는다
				if (r != null && !isBigUnit(range)) w.units = r[1] - r[0] + 1;
				String until = item == null || check ? "" : text(item.get("targetEndDate"));
				if (!until.isEmpty()) w.until = LocalDate.parse(until);
				if (!check) w.days = studyDaysOf(item);                    // 시험 직전 점검은 요일을 따지지 않는다
				works.add(w);
			}
			for (Work w : works) {
				if (w.need <= 0) w.need = (double) roomSum / works.size();   // 분량을 셀 수 없는 항목은 시간을 항목 수로 나눈 몫만큼 한다
			}
			// 시험 전날은 그날 시간을 모두 다음 날 시험 과목(이 과목)에 쓴다. 전날을 먼저 채우고 남은 분량을 다른 날에 나눈다
			List<Room> eves = new ArrayList<>();
			for (Room r : rooms) if (r.eve) eves.add(r);
			if (!eves.isEmpty()) {
				for (Room r : eves) fillEve(code, sec, r, works);
				rooms = new ArrayList<>(rooms);
				rooms.removeAll(eves);
				if (rooms.isEmpty()) return;
			}
			for (Work w : works) {
				w.left = w.need;
				if (w.until != null && rooms.get(0).day.isAfter(w.until)) w.until = null;   // 이 구간에서는 끝낼 날을 지킬 수 없으면 구간 전체를 쓴다
				if (w.days != null) {                                        // 이 구간에 그 요일이 (끝낼 날 전에) 하루도 없으면 요일을 따지지 않는다
					boolean any = false;
					for (Room r : rooms) if (!offDay(w, r) && (w.until == null || !r.day.isAfter(w.until)) && r.minutes > 0) any = true;
					if (!any) w.days = null;
				}
				int most = 0;
				for (Room r : rooms) {
					if (w.until != null && r.day.isAfter(w.until)) continue;
					if (offDay(w, r)) continue;
					w.window += r.minutes;
					w.lastDay = r.day;
					if (r.minutes >= most) { most = r.minutes; w.bigDay = r.day; }
				}
			}
	 
			for (Room room : rooms) {
				List<Work> open = new ArrayList<>();
				double density = 0;                                          // 남은 필요 시간 ÷ 남은 시간. 1을 넘으면 시간이 모자란 것
				for (Work w : works) {
					if (w.until != null && room.day.isAfter(w.until)) continue;
					if (offDay(w, room)) continue;                           // 하지 않는 요일
					open.add(w);
					density += w.left / w.window;
				}
				double squeeze = Math.max(1, density);
				List<Work> ready = new ArrayList<>();
				for (Work w : open) {
					double add = room.minutes * (w.left / w.window) / squeeze;
					w.credit += add;
					w.left -= add;
					w.window -= room.minutes;
					if (w.units > 0 && w.count >= w.units) continue;         // 하루에 하나씩 줘도 남은 쪽·강·Day가 없다
					double one = w.units == 0 ? 0 : w.need / w.units / squeeze;   // 쪽·강·Day 하나에 드는 분
					double enough = room.day.equals(w.lastDay) ? SLOT_MIN : Math.max(SLOT_MIN, one * (density > 1 ? 0.6 : 0.95));
					if (w.credit >= enough - 0.01) ready.add(w);
				}
				if (ready.isEmpty() && density > 1) {                        // 시간이 모자란 구간은 하루도 비우지 않는다. 가장 많이 쌓인 항목을 준다
					Work most = null;
					for (Work w : open) {
						if (w.units > 0 && w.count >= w.units) continue;
						if (most == null || w.credit > most.credit) most = w;
					}
					if (most != null) ready.add(most);
				}
				ready.sort((x, y) -> Double.compare(y.credit, x.credit));
				int max = Math.max(1, room.minutes / SLOT_STEP);
				List<Work> picked = new ArrayList<>(ready.subList(0, Math.min(max, ready.size())));
				for (Work w : open) {
					if (w.must(room.day) && !picked.contains(w)) picked.add(w);
				}
				if (picked.isEmpty()) continue;                              // 오늘은 이 과목을 비워 둔다
	 
				Map<String, Integer> share;
				while (true) {
					Map<String, Integer> weights = new LinkedHashMap<>();
					double sum = 0;
					for (Work w : works) {                                   // 항목 순서대로
						if (!picked.contains(w)) continue;
						double ask = Math.max(w.credit, w.must(room.day) ? SLOT_MIN : 0);
						sum += ask;
						weights.put(w.key, (int) Math.max(1, Math.round(ask * 100)));
					}
					if (density <= 1 && sum > room.minutes && picked.size() > 1) {   // 시간이 넉넉하면 눌러 담지 않고 다음 날로 미룬다
						Work later = null;
						for (Work w : picked) {
							if (w.must(room.day) || room.day.equals(w.lastDay)) continue;
							if (later == null || w.credit < later.credit) later = w;
						}
						if (later != null) {
							picked.remove(later);
							continue;
						}
					}
					int today = density > 1 ? room.minutes : Math.min(room.minutes, (int) Math.round(sum / 5) * 5);   // 시간이 넉넉하면 쌓인 몫만큼만 쓴다
					share = splitByWeight(today, weights);
					Work drop = null;
					for (Work w : picked) {
						if (!w.must(room.day) && share.get(w.key) < SLOT_MIN && (drop == null || share.get(w.key) < share.get(drop.key))) drop = w;
					}
					if (drop == null || picked.size() == 1) break;
					picked.remove(drop);
				}
				for (Work w : picked) {                                      // 꼭 넣을 항목의 몫이 너무 작으면 가장 많이 받은 항목에서 옮긴다
					while (w.must(room.day) && share.get(w.key) < SLOT_MIN) {
						String big = w.key;
						for (String k : share.keySet()) if (share.get(k) > share.get(big)) big = k;
						if (share.get(big) - 5 <= share.get(w.key)) break;
						share.merge(big, -5, Integer::sum);
						share.merge(w.key, 5, Integer::sum);
					}
				}
				for (Work w : works) {
					int m = share.getOrDefault(w.key, 0);
					if (m <= 0) continue;
					Slot s = newSlot(code, w.key, sec, false);
					s.minutes = m;
					room.slots.add(s);
					w.credit -= m;
					w.count++;
				}
			}
		}
	 
		/** 과목의 구간 하나에 든 시간과 필요한 시간. 과목끼리 시간을 옮길 때 쓴다 */
		private static class Load {
			String code;
			int need;                        // 이 구간의 할 분량 (분)
			int sum;                         // 인강과 제안을 뺀 이 구간의 시간
			Map<Integer, Integer> free = new LinkedHashMap<>();   // 날짜 번호 → 할 일과 제안을 넣고 남은 분
		}
	 
		/** 그날 과목에서 할 일과 제안을 넣고 남은 분 */
		private static int leftOver(Map<String, Object> row, List<Slot> slots, String code) {
			int left = intOf(((Map<?, ?>) row.get("minutes")).get(code));
			for (Slot s : slots) if (code.equals(s.code)) left -= s.minutes;
			return Math.max(0, left);
		}
	 
		/** 그날 시간 m분을 from 과목에서 to 과목으로 옮긴다. 하루 전체 시간은 그대로다 */
		private static void moveMinutes(Map<String, Object> row, String from, String to, int m) {
			Map<String, Object> minutes = (Map<String, Object>) row.get("minutes");
			minutes.put(from, intOf(minutes.get(from)) - m);
			minutes.put(to, intOf(minutes.get(to)) + m);
		}
	 
		/**
		 * 할 일과 제안을 넣고도 남은 시간을, 같은 날 시간이 모자란 과목으로 옮긴다. days[].minutes를 고친다.
		 * - 내주는 과목의 할 일과 제안은 그대로다. 하루 전체 시간도 그대로다
		 * - 시험 전날은 그 과목만 하는 날이라 옮기지 않는다
		 * - 분량을 셀 수 없는 항목이 있는 구간은 남는지 알 수 없어 주지도 받지도 않는다
		 * 반환: 시간을 받은 "과목|구간 번호". 이 구간은 할 일을 다시 나눠야 한다(refill)
		 */
		private static Set<String> lendSpare(List<Map<String, Object>> days, List<List<Slot>> perDay,
				Map<String, List<Map<String, Object>>> sectionsOf, Map<String, Map<String, Map<String, Object>>> itemsOf) {
			Map<String, Load> loads = new LinkedHashMap<>();                 // "과목|구간 번호"
			for (int i = 0; i < days.size(); i++) {
				Map<String, Object> row = days.get(i);
				LocalDate day = LocalDate.parse(text(row.get("date")));
				for (Map.Entry<?, ?> e : ((Map<?, ?>) row.get("minutes")).entrySet()) {
					String code = text(e.getKey());
					Map<String, Object> sec = sectionContaining(sectionsOf.get(code), day);
					if (sec == null) continue;
					Load load = loads.computeIfAbsent(code + "|" + intOf(sec.get("sectionNo")),
							k -> newLoad(code, sec, sectionsOf.get(code), itemsOf.getOrDefault(code, new HashMap<>())));
					int room = intOf(e.getValue());                          // 인강과 제안을 뺀 시간
					for (Slot s : perDay.get(i)) if (code.equals(s.code) && (s.fixed || s.seedId != null)) room -= s.minutes;
					load.sum += Math.max(0, room);
					if (!Boolean.TRUE.equals(row.get("eve"))) load.free.put(i, leftOver(row, perDay.get(i), code));
				}
			}
	 
			Set<String> changed = new LinkedHashSet<>();
			List<String> takers = new ArrayList<>();
			for (String k : loads.keySet()) if (loads.get(k).need > loads.get(k).sum) takers.add(k);
			takers.sort(Comparator.comparingDouble(k -> (double) loads.get(k).sum / loads.get(k).need));   // 많이 모자란 과목부터
			for (String k : takers) {
				Load to = loads.get(k);
				for (Load from : loads.values()) {
					int amount = Math.min(to.need - to.sum, from.sum - from.need);
					if (from.need == 0 || from.code.equals(to.code) || amount <= 0) continue;
					Map<String, Integer> can = new LinkedHashMap<>();        // 날짜 번호 → 내줄 수 있는 분
					int total = 0;
					for (int i : to.free.keySet()) {
						int v = from.free.getOrDefault(i, 0);
						if (v <= 0) continue;
						can.put(String.valueOf(i), v);
						total += v;
					}
					amount = Math.min(amount, total) / 5 * 5;
					if (amount <= 0) continue;
					for (Map.Entry<String, Integer> e : splitByWeight(amount, can).entrySet()) {
						int i = Integer.parseInt(e.getKey()), m = Math.min(e.getValue(), can.get(e.getKey()));
						if (m <= 0) continue;
						moveMinutes(days.get(i), from.code, to.code, m);
						from.free.merge(i, -m, Integer::sum);
						from.sum -= m;
						to.sum += m;
						changed.add(k);
					}
				}
			}
			return changed;
		}
	 
		/**
		 * 시간을 더 받은 구간의 할 일을 늘어난 시간에 맞춰 다시 나눈다. 인강과 이미 넣은 제안은 그대로 둔다.
		 * 다시 나눴더니 제안이 그 단원을 공부하기 전에 오거나 할 일 시간이 오히려 줄면, 할 일은 처음 그대로 두고 시간만 늘린다
		 */
		private static void refill(String code, int sectionNo, List<Map<String, Object>> days, List<List<Slot>> perDay, List<Map<String, Object>> allSug,
				Map<String, List<Map<String, Object>>> sectionsOf, Map<String, Map<String, Map<String, Object>>> itemsOf) {
			Map<String, Map<String, Object>> seeds = new HashMap<>();
			for (Map<String, Object> sg : allSug) seeds.put(text(sg.get("seedId")), sg);
			Map<String, Object> sec = null;
			List<Room> rooms = new ArrayList<>();
			Map<Integer, List<Slot>> before = new LinkedHashMap<>();         // 날짜 번호 → 처음 할 일
			Map<Integer, Integer> roomOf = new HashMap<>();
			for (int i = 0; i < days.size(); i++) {
				LocalDate day = LocalDate.parse(text(days.get(i).get("date")));
				Map<String, Object> at = sectionContaining(sectionsOf.get(code), day);
				if (at == null || intOf(at.get("sectionNo")) != sectionNo) continue;
				sec = at;
				Room room = new Room();
				room.day = day;
				room.minutes = intOf(((Map<?, ?>) days.get(i).get("minutes")).get(code));
				room.slots = perDay.get(i);
				room.eve = Boolean.TRUE.equals(days.get(i).get("eve"));
				List<Slot> mine = new ArrayList<>();
				for (Slot s : room.slots) {
					if (!code.equals(s.code)) continue;
					if (s.fixed || s.seedId != null) room.minutes -= s.minutes;
					else mine.add(s);
				}
				room.slots.removeAll(mine);
				before.put(i, mine);
				roomOf.put(i, room.minutes);
				if (room.minutes > 0) rooms.add(room);
			}
			if (rooms.isEmpty()) return;
			Map<Slot, String[]> cut = new IdentityHashMap<>();               // 처음에 나눈 범위. 되돌릴 때 이어진 다른 구간의 범위도 되돌린다
			for (List<Slot> slots : perDay) {
				for (Slot s : slots) if (s.shared && code.equals(s.code)) cut.put(s, new String[] { s.piece, s.pages, s.sub, s.subMore });
			}
			for (List<Slot> slots : before.values()) {
				for (Slot s : slots) if (s.shared) cut.put(s, new String[] { s.piece, s.pages, s.sub, s.subMore });
			}
			fillSection(code, sec, rooms, itemsOf.getOrDefault(code, new HashMap<>()), sectionsOf.get(code));
			cutRanges(perDay, itemsOf, code + "|" + sectionNo + "|");
	 
			boolean early = false;                                           // 공부하기 전에 오게 된 범위·족보 제안이 있는지
			for (int i = 0; i < perDay.size(); i++) {
				for (Slot s : perDay.get(i)) {
					Map<String, Object> sg = s.seedId == null || !code.equals(s.code) ? null : seeds.get(s.seedId);
					if (sg != null && suggestRank(sg) != 0 && studiedDay(sg, code, perDay, itemsOf) >= i) early = true;
				}
			}
			int was = 0, now = 0;                                            // 이 구간의 할 일 시간 (다시 나누기 전, 뒤)
			for (int i : before.keySet()) {
				for (Slot s : before.get(i)) was += s.minutes;
				for (Slot s : perDay.get(i)) if (code.equals(s.code) && !s.fixed && s.seedId == null) now += s.minutes;
			}
			if (early || now < was) {
				for (int i : before.keySet()) {
					perDay.get(i).removeIf(s -> code.equals(s.code) && !s.fixed && s.seedId == null);
					Map<String, Integer> weights = new LinkedHashMap<>();
					for (Slot s : before.get(i)) weights.put(s.itemKey, s.minutes);
					Map<String, Integer> share = splitByWeight(roomOf.get(i), weights);
					for (Slot s : before.get(i)) s.minutes = Math.max(s.minutes, share.get(s.itemKey));
					perDay.get(i).addAll(before.get(i));                    // 범위도 처음에 나눈 그대로다
				}
				cut.forEach((s, c) -> {
					s.piece = c[0];
					s.pages = c[1];
					s.sub = c[2];
					s.subMore = c[3];
				});
			}
			for (List<Slot> slots : perDay) slots.sort(Comparator.comparingInt(s -> s.seedId == null ? 0 : 1));   // 제안은 할 일 뒤에 (순서는 유지된다)
		}
	 
		/**
		 * 같은 (과목, 구간, 항목)의 슬롯을 날짜순으로 모아 구간 범위를 앞에서부터 나눠 준다. slotKey가 only로 시작하는 것만 나눈다(빈 문자열이면 모두).
		 * 같은 범위를 여러 구간에 나눠 하는 항목(shared)은 구간을 이어서 나눈다. 한 구간만 다시 나눌 때도 이어진 구간을 함께 나눈다
		 */
		private static void cutRanges(List<List<Slot>> perDay, Map<String, Map<String, Map<String, Object>>> itemsOf, String only) {
			Map<String, List<Slot>> sameItem = new LinkedHashMap<>();
			for (List<Slot> ds : perDay) {
				for (Slot s : ds) {
					if (s.itemKey.isEmpty() || "FINAL_CHECK".equals(s.kind)) continue;
					if (!slotKey(s).startsWith(only) && !(s.shared && only.startsWith(s.code + "|"))) continue;
					s.piece = s.pages = s.sub = null;                        // 다시 나눌 때 앞에서 나눈 값이 남지 않게
					s.subMore = "";
					sameItem.computeIfAbsent(s.shared ? s.code + "|" + s.itemKey + "|" + s.range : slotKey(s), k -> new ArrayList<>()).add(s);
				}
			}
			for (List<Slot> g : sameItem.values()) {
				Map<String, Object> item = itemsOf.getOrDefault(g.get(0).code, new HashMap<>()).get(g.get(0).itemKey);
				if (assignByPages(g, item)) continue;                        // 목차에 쪽이 있으면 쪽수로 나눈다
				assignPieces(g);
				assignPages(g, item);
			}
		}
	 
		/** 구간 하나의 할 분량. 셀 수 없는 항목이 있으면 need = 0 */
		private static Load newLoad(String code, Map<String, Object> sec, List<Map<String, Object>> sections, Map<String, Map<String, Object>> items) {
			Load load = new Load();
			load.code = code;
			boolean check = "FINAL_CHECK".equals(text(sec.get("kind")));
			if (!(sec.get("allocations") instanceof List)) return load;
			for (Object a : (List<?>) sec.get("allocations")) {
				String key = text(((Map<?, ?>) a).get("itemKey"));
				Map<String, Object> item = items.get(key);
				if (!check && isFixedLecture(item)) continue;
				int need = check ? reviewMinutes(key, sections, item) : allocMinutes((Map<?, ?>) a, item);
				if (need == 0) {
					load.need = 0;
					return load;
				}
				load.need += need;
			}
			return load;
		}
	 
		/**
		 * 같은 (과목, 구간, 항목)의 슬롯들에 구간 범위를 앞에서부터 나눠 준다. 빠지거나 겹치는 곳이 없다.
		 * 날이 범위 수보다 많으면 같은 쪽·단원을 며칠 이어서 한다. 숫자 범위 하나가 아니면 자르지 않는다(piece = null)
		 */
		private static void assignPieces(List<Slot> slots) {
			String range = slots.get(0).range;
			int[] r = sliceRange(range);
			if (r == null) return;
			Matcher mt = SLICE_RE.matcher(range.trim());
			mt.matches();
			int[][] parts = spread(slots, r[1] - r[0] + 1);
			for (int i = 0; i < slots.size(); i++) {
				int a = r[0] + parts[i][0], b = r[0] + parts[i][1];
				slots.get(i).piece = mt.group(1) + (a == b ? "" + a : a + "~" + b) + mt.group(4);
			}
		}
	 
		/** 0 ~ n-1번을 슬롯들의 시간에 맞춰 앞에서부터 나눈 { 첫 번호, 끝 번호 }. 빠지는 번호가 없고, 슬롯이 더 많으면 같은 번호가 이어진다 */
		private static int[][] spread(List<Slot> slots, int n) {
			int size = slots.size();
			int[][] out = new int[size][];
			double total = 0, cum = 0;
			for (Slot s : slots) total += s.minutes;
			int prev = size > n ? -1 : 0;                                  // 나눌 때: 마지막으로 준 번호 / 자를 때: 다음에 줄 번호
			for (int i = 0; i < size; i++) {
				Slot s = slots.get(i);
				int left = size - 1 - i, lo, hi;
				if (size > n) {
					int u = (int) (n * (cum + s.minutes / 2.0) / total);
					u = Math.max(Math.max(u, prev), n - 1 - left);
					u = Math.min(Math.min(u, prev + 1), n - 1);
					lo = hi = u;
					prev = u;
				} else {
					int end = (int) Math.round(n * (cum + s.minutes) / total);
					end = Math.min(Math.max(end, prev + 1), n - left);
					lo = prev;
					hi = end - 1;
					prev = end;
				}
				cum += s.minutes;
				out[i] = new int[] { lo, hi };
			}
			return out;
		}
	 
		private static final double UNIT_SNAP = 0.25;     // 단원이 바뀌는 쪽이 하루 분량의 이 비율 안에 있으면 거기서 끊는다 (임시)
		private static final double SUB_SNAP = 0.15;      // 소단원이 바뀌는 쪽은 이 비율 안에 있을 때만 (임시)
	 
		/**
		 * 단원으로 적은 범위이고 목차에서 쪽을 다 알면, 구간의 쪽수를 날마다 받은 시간에 비례해 나눈다. 빠지거나 겹치는 쪽이 없다.
		 * 날마다 남은 쪽수를 남은 시간으로 다시 나누고, 단원·소단원이 바뀌는 쪽이 가까우면 거기서 끊는다.
		 * 쪽을 모르는 단원이 있거나, 끝 쪽을 모르는 마지막 부분을 여러 날로 나눠야 하면 나누지 않고 false (단원·소단원 수로 나눈다)
		 */
		private static boolean assignByPages(List<Slot> slots, Map<String, Object> item) {
			String range = slots.get(0).range;
			int[] u = item != null && isBigUnit(range) ? unitRange(range) : null;
			if (u == null) return false;
			Object toc = item.get("toc");
			List<Integer> unitFroms = new ArrayList<>();                   // 단원마다 시작 쪽
			TreeSet<Integer> subFroms = new TreeSet<>();
			int end = 0;                                                   // 범위의 끝 쪽. 모르면 0
			for (int k = u[0]; k <= u[1]; k++) {
				UnitSpan one = unitSpan(toc, new int[] { k, k });
				if (one == null || one.from <= 0) return false;
				if (!unitFroms.isEmpty() && one.from <= unitFroms.get(unitFroms.size() - 1)) return false;
				unitFroms.add(one.from);
				subFroms.addAll(one.subFroms);
				end = one.to;
			}
			int start = unitFroms.get(0), lastKnown = unitFroms.get(unitFroms.size() - 1);
			for (int f : subFroms) if (f > lastKnown && (end == 0 || f <= end)) lastKnown = f;
	 
			int guess = end;                                               // 끝 쪽을 모르면 앞부분의 평균 길이로 어림한다. 나눌 때만 쓰고 화면에는 안 보인다
			if (end == 0) {
				TreeSet<Integer> marks = new TreeSet<>(subFroms);
				marks.addAll(unitFroms);
				int parts = marks.subSet(start, lastKnown).size();
				if (parts == 0 && slots.size() > 1) return false;
				guess = lastKnown + (parts == 0 ? 1 : Math.max(1, (lastKnown - start) / parts)) - 1;
			}
			if (guess - start + 1 < slots.size()) return false;
	 
			int[] cut = new int[slots.size() + 1];                         // cut[i]: i번째 날의 첫 쪽
			cut[0] = start;
			cut[slots.size()] = guess + 1;
			double left = 0;
			for (Slot s : slots) left += s.minutes;
			for (int i = 1; i < slots.size(); i++) {
				double day = (guess + 1 - cut[i - 1]) * slots.get(i - 1).minutes / left;
				left -= slots.get(i - 1).minutes;
				int lo = cut[i - 1] + 1, hi = guess + 1 - (slots.size() - i);
				int want = Math.min(Math.max((int) Math.round(cut[i - 1] + day), lo), hi);
				int near = nearest(unitFroms, want, day * UNIT_SNAP, lo, hi);
				if (near == 0) near = nearest(subFroms, want, day * SUB_SNAP, lo, hi);
				cut[i] = near == 0 ? want : near;
				if (end == 0 && cut[i] > lastKnown) return false;          // 끝을 모르는 부분 안에서는 쪽을 지어내지 않는다
			}
	 
			Matcher mt = SLICE_RE.matcher(range.trim());
			boolean sliced = mt.matches();
			for (int i = 0; i < slots.size(); i++) {
				int from = cut[i], to = cut[i + 1] - 1, a = u[0], b = u[0];
				for (int k = 0; k < unitFroms.size(); k++) {
					if (unitFroms.get(k) <= from) a = u[0] + k;
					if (unitFroms.get(k) <= to) b = u[0] + k;
				}
				Slot s = slots.get(i);
				if (sliced) s.piece = mt.group(1) + (a == b ? "" + a : a + "~" + b) + mt.group(4);
				s.pages = pageText(from, end == 0 && i == slots.size() - 1 ? 0 : to);
			}
			return true;
		}
	 
		/** marks 중 want에서 gap쪽 안에 있고 lo~hi에 드는 가장 가까운 쪽. 없으면 0 */
		private static int nearest(Collection<Integer> marks, int want, double gap, int lo, int hi) {
			int best = 0;
			for (int m : marks) {
				if (m < lo || m > hi || Math.abs(m - want) > gap) continue;
				if (best == 0 || Math.abs(m - want) < Math.abs(best - want)) best = m;
			}
			return best;
		}
	 
		/**
		 * 단원으로 적은 범위이면 목차에서 그날 할 쪽을 찾아 적어 둔다 (assignPieces 다음에 부른다).
		 * - 같은 단원을 여러 날 하면 소단원이 바뀌는 쪽에서 나누고, 한 소단원을 여러 날 하면 그 쪽수를 다시 나눈다
		 * - 쪽을 모르면 소단원 이름을 적는다. 단원을 하루에 다 하면 이름은 적지 않는다
		 * - 목차에서 단원을 못 찾거나 쪽도 소단원도 없으면 지금처럼 단원만 보여 준다
		 */
		private static void assignPages(List<Slot> slots, Map<String, Object> item) {
			if (item == null || !isBigUnit(slots.get(0).range)) return;
			for (int i = 0; i < slots.size(); ) {
				String range = shownRange(slots.get(i));
				int j = i + 1;
				while (j < slots.size() && shownRange(slots.get(j)).equals(range)) j++;
				List<Slot> same = slots.subList(i, j);                     // 같은 단원을 하는 날들
				i = j;
				int[] u = unitRange(range);
				UnitSpan sp = u == null ? null : unitSpan(item.get("toc"), u);
				if (sp == null) continue;

				int n = Math.max(1, sp.subNames.size());                   // 소단원이 없으면 단원 전체를 하나로 본다
				int[][] parts = spread(same, n);
				for (int k = 0; k < same.size(); ) {
					int a = parts[k][0], b = parts[k][1], e = k + 1;
					while (e < same.size() && parts[e][0] == a) e++;
					List<Slot> days = same.subList(k, e);                  // 같은 소단원을 하는 날들
					k = e;
					int from = a == 0 ? sp.from : sp.subFroms.get(a);
					int to = b == n - 1 ? sp.to : endPage(from, sp.subFroms.get(b + 1));
					if (to < from) to = 0;
					if (from > 0) {
						if (days.size() > 1 && to > 0 && to - from + 1 >= days.size()) {
							int[][] pg = spread(days, to - from + 1);
							for (int d = 0; d < days.size(); d++) days.get(d).pages = pageText(from + pg[d][0], from + pg[d][1]);
						} else {
							for (int d = 0; d < days.size(); d++) days.get(d).pages = pageText(from, to) + (days.size() > 1 ? ", " + (d + 1) + "/" + days.size() : "");
						}
					} else if (!sp.subNames.isEmpty() && !(days.size() == 1 && a == 0 && b == n - 1)) {
						for (int d = 0; d < days.size(); d++) {
							days.get(d).sub = sp.subNames.get(a);
							days.get(d).subMore = b > a ? " 외 " + (b - a) + "개" : days.size() > 1 ? " " + (d + 1) + "/" + days.size() : "";
						}
					}
				}
			}
		}
	 
		/** "p.46~65". 끝 쪽을 모르면(0) "p.46~" */
		private static String pageText(int from, int to) {
			return "p." + from + (to == from ? "" : "~" + (to > 0 ? to : ""));
		}
	 
		private static final int TITLE_MAX = 30;         // 할 일 제목 글자 수
		private static final int LABEL_KEEP = 8;         // 괄호를 넣느라 교재 이름을 줄여도 이만큼은 남긴다
	 
		/** 제목에서 범위 뒤에 붙일 괄호. 쪽을 알면 쪽, 모르면 소단원 이름. 자리가 없으면 빈 문자열. other는 괄호를 뺀 나머지 글자 수(교재 이름 제외) */
		private static String rangeNote(Slot s, String label, int other) {
			int room = TITLE_MAX - other - Math.min(label.length(), LABEL_KEEP) - 3;                    // 3: 빈칸과 괄호
			if (s.pages != null) return s.pages.length() <= room ? " (" + s.pages + ")" : "";
			if (s.sub == null) return "";
			room -= s.subMore.length();
			return room < Math.min(5, s.sub.length()) ? "" : " (" + clip(s.sub, room) + s.subMore + ")";
		}
	 
		private static String clip(String s, int max) {
			return s.length() <= max ? s : s.substring(0, max - 1).trim() + "…";
		}
	 
		/** 할 일에 보여 줄 범위. 잘라 준 범위가 있으면 그것, 없으면 구간 범위 */
		private static String shownRange(Slot s) {
			return s.piece != null ? s.piece : s.range;
		}
	 
		/**
		 * 제안을 넣는 순서. 작을수록 먼저 넣는다.
		 * 정해 둔 순서: 내신은 레벨테스트 → 족보 기반 → 범위, 정시는 레벨테스트 → 약점 기반 → 유사 문제.
		 * 약점 기반은 2, 유사 문제는 3(둘 다 범위 제안처럼 고르게 넣는다)
		 */
		private static int suggestRank(Map<String, Object> sg) {
			String origin = text(sg.get("originType"));
			return "LEVEL_TEST".equals(origin) ? 0 : "JOKBO".equals(origin) ? 1 : PlanWeakService.ORIGIN.equals(origin) ? 2
					: PlanSimilarService.ORIGIN.equals(origin) ? 3 : 9;
		}
	 
		/**
		 * 추천(recommended) 제안을 남는 시간에 넣는다. 내 할 일 시간은 줄이지 않는다.
		 * - 먼저 같은 과목의 남는 시간에 넣고, 못 넣은 제안은 같은 날 다른 과목의 남는 시간을 받아 넣는다 (시험 전날은 빼고)
		 * - 과목마다 하루 1개, 하루 전체 2개, 과목의 남는 시간 절반까지. 점검 구간에는 넣지 않는다
		 * - 시험 전날은 점검 구간이어도 다음 날 시험 과목의 제안만 넣는다. 절반 제한 없이 남는 시간에 들어가면 넣는다
		 * - 레벨테스트는 앞쪽부터, 범위 제안은 그 단원을 공부한 뒤에 고르게 넣는다. 약점 제안은 레벨테스트 다음 날부터 고르게 넣는다
		 * - 유사 문제는 같은 단원의 약점 제안이 들어간 날 다음 날부터 넣는다
		 * - 족보는 그 단원을 공부한 뒤, 점검 구간 전의 뒤쪽 날부터 넣는다
		 * - 자리가 없으면 넣지 않는다. 그 제안은 제안 칸에 남는다
		 */
		private static void placeSuggestions(List<Map<String, Object>> all, List<Map<String, Object>> days, List<List<Slot>> perDay,
				Map<String, List<Map<String, Object>>> sectionsOf, Map<String, Map<String, Map<String, Object>>> itemsOf) {
			List<Map<String, Object>> order = new ArrayList<>();
			Map<String, Integer> scopeCount = new HashMap<>();               // 과목마다 넣을 범위 제안 수
			for (Map<String, Object> sg : all) {
				if (!Boolean.TRUE.equals(sg.get("recommended"))) continue;
				order.add(sg);
				if (suggestRank(sg) >= 2) scopeCount.merge(text(sg.get("subject")), 1, Integer::sum);   // 고르게 퍼뜨리는 제안 (범위·약점)
			}
			if (order.isEmpty()) return;
			order.sort(Comparator.<Map<String, Object>>comparingInt(sg -> suggestRank(sg))
					.thenComparingInt(sg -> suggestRank(sg) == 0 ? intOf(sg.get("priority")) : 0));
	 
			// 과목·날짜마다 남는 시간. 넣을 수 없는 날은 0
			Map<String, int[]> spareOf = new HashMap<>();
			Map<String, Integer> budget = new HashMap<>();
			for (String code : sectionsOf.keySet()) {
				int[] spare = new int[days.size()];
				int sum = 0;
				for (int i = 0; i < spare.length; i++) {
					Map<String, Object> row = days.get(i);
					Map<String, Object> sec = sectionContaining(sectionsOf.get(code), LocalDate.parse(text(row.get("date"))));
					boolean eve = Boolean.TRUE.equals(row.get("eve"));       // 시험 전날의 minutes에는 다음 날 시험 과목만 들어 있다
					if (sec == null || !eve && !"NORMAL".equals(text(sec.get("kind")))) continue;
					int left = intOf(((Map<?, ?>) row.get("minutes")).get(code));
					for (Slot s : perDay.get(i)) if (code.equals(s.code)) left -= s.minutes;
					spare[i] = Math.max(0, left);
					if (!eve) sum += spare[i];
				}
				spareOf.put(code, spare);
				budget.put(code, sum / SUGGEST_SHARE);
			}
	 
			boolean[] eves = new boolean[days.size()];
			boolean[] notEves = new boolean[days.size()];
			for (int i = 0; i < eves.length; i++) {
				eves[i] = Boolean.TRUE.equals(days.get(i).get("eve"));
				notEves[i] = !eves[i];
			}
			int[] perDayCount = new int[days.size()];
			Map<String, List<Integer>> usedDays = new HashMap<>();           // 과목마다 제안을 넣은 날 번호
			Map<String, Integer> afterLevel = new HashMap<>();               // 과목마다 마지막 레벨테스트 제안 다음 날 번호
			Map<String, Integer> scopeNo = new HashMap<>();
			Map<String, Integer> weakAt = new HashMap<>();                  // "과목|단원" → 약점 제안을 넣은 날 번호
			List<Map<String, Object>> todo = new ArrayList<>(order);
			todo.addAll(order);                                              // 첫 바퀴는 같은 과목의 시간, 둘째 바퀴는 못 넣은 제안만 다른 과목의 시간
			Set<Map<String, Object>> placed = Collections.newSetFromMap(new IdentityHashMap<>());
			for (int t = 0; t < todo.size(); t++) {
				Map<String, Object> sg = todo.get(t);
				boolean borrow = t >= order.size();
				String code = text(sg.get("subject"));
				if (!spareOf.containsKey(code) || placed.contains(sg)) continue;
				int[] spare = borrow ? othersSpare(code, days, perDay, sectionsOf.get(code)) : spareOf.get(code);
				boolean levelTest = suggestRank(sg) == 0;
				int minutes = levelTest && intOf(sg.get("estMinutes")) > 0 ? intOf(sg.get("estMinutes")) : SUGGEST_MINUTES;
				boolean eveOnly = !borrow && minutes > budget.get(code);     // 평소 몫을 다 썼으면 시험 전날만 본다
	 
				boolean jokbo = suggestRank(sg) == 1;
				int from = 0, spread = 0;
				if (jokbo) {
					from = spread = Math.max(afterLevel.getOrDefault(code, 0), studiedDay(sg, code, perDay, itemsOf) + 1);
				} else if (!levelTest) {
					from = Math.max(afterLevel.getOrDefault(code, 0), studiedDay(sg, code, perDay, itemsOf) + 1);
					int no = borrow ? 0 : scopeNo.merge(code, 1, Integer::sum) - 1;
					int start = afterLevel.getOrDefault(code, 0), last = spare.length - 1;
					while (last > start && spare[last] == 0) last--;
					spread = start + (last - start + 1) * no / scopeCount.get(code);   // 남은 기간을 제안 수로 나눈 자리
					if (suggestRank(sg) == 3) from = Math.max(from, weakAt.getOrDefault(code + "|" + text(sg.get("topic")), -1) + 1);
				}
				List<Integer> used = usedDays.computeIfAbsent(code, k -> new ArrayList<>());
				int at = -1;
				if (jokbo && !eveOnly) {                                     // 뒤쪽 날부터 거꾸로 찾는다
					for (int i = spare.length - 1; i >= from && at < 0; i--) {
						if (freeDay(i, spare, minutes, perDayCount, used, notEves) == i) at = i;
					}
				}
				if (at < 0) at = freeDay(Math.max(from, spread), spare, minutes, perDayCount, used, eveOnly ? eves : null);
				if (at < 0 && spread > from) at = freeDay(from, spare, minutes, perDayCount, used, eveOnly ? eves : null);
				if (at < 0) continue;
	 
				Slot s = new Slot();
				s.code = code;
				s.seedId = text(sg.get("seedId"));
				s.suggestTitle = text(sg.get("title"));
				s.minutes = minutes;
				if (borrow) takeMinutes(code, minutes, days.get(at), perDay.get(at));
				perDay.get(at).add(s);
				placed.add(sg);
				if (!borrow) spare[at] -= minutes;
				if (!borrow && !eves[at]) budget.merge(code, -minutes, Integer::sum);
				perDayCount[at]++;
				used.add(at);
				if (levelTest) afterLevel.merge(code, at + 1, Math::max);
				if (suggestRank(sg) == 2) weakAt.put(code + "|" + text(sg.get("topic")), at);
			}
		}
	 
		/** 날짜마다 다른 과목들에 남은 분. 시험 전날이거나, 이 과목이 공부하지 않는 날·점검 구간이면 0 */
		private static int[] othersSpare(String code, List<Map<String, Object>> days, List<List<Slot>> perDay, List<Map<String, Object>> sections) {
			int[] out = new int[days.size()];
			for (int i = 0; i < out.length; i++) {
				Map<String, Object> row = days.get(i), sec = sectionContaining(sections, LocalDate.parse(text(row.get("date"))));
				Map<?, ?> minutes = (Map<?, ?>) row.get("minutes");
				if (Boolean.TRUE.equals(row.get("eve")) || sec == null || !"NORMAL".equals(text(sec.get("kind"))) || intOf(minutes.get(code)) <= 0) continue;
				for (Object c : minutes.keySet()) if (!code.equals(text(c))) out[i] += leftOver(row, perDay.get(i), text(c));
			}
			return out;
		}
	 
		/** 그날 많이 남은 과목부터 모두 m분을 받아 code 과목으로 옮긴다 */
		private static void takeMinutes(String code, int m, Map<String, Object> row, List<Slot> slots) {
			List<String> from = new ArrayList<>();
			for (Object c : ((Map<?, ?>) row.get("minutes")).keySet()) if (!code.equals(text(c))) from.add(text(c));
			from.sort(Comparator.comparingInt(c -> -leftOver(row, slots, c)));
			for (String c : from) {
				int v = Math.min(m, leftOver(row, slots, c));
				if (v <= 0) continue;
				moveMinutes(row, c, code, v);
				m -= v;
			}
		}
	 
		/** from번째 날부터 제안을 넣을 수 있는 첫날. 없으면 -1. only가 있으면 true인 날만 본다 */
		private static int freeDay(int from, int[] spare, int minutes, int[] perDayCount, List<Integer> used, boolean[] only) {
			for (int i = from; i < spare.length; i++) {
				if (only != null && !only[i]) continue;
				if (spare[i] < minutes || perDayCount[i] >= SUGGEST_PER_DAY) continue;
				boolean near = false;
				for (int u : used) if (Math.abs(u - i) < SUGGEST_GAP_DAYS) near = true;
				if (!near) return i;
			}
			return -1;
		}
	 
		/** 범위·족보 제안의 단원을 내 할 일에서 마지막으로 공부하는 날 번호. 할 일의 범위가 쪽이면 목차의 쪽으로 단원을 찾는다. 찾을 수 없으면 -1 */
		private static int studiedDay(Map<String, Object> sg, String code, List<List<Slot>> perDay, Map<String, Map<String, Map<String, Object>>> itemsOf) {
			String key = text(sg.get("itemKey")), topic = text(sg.get("topic"));
			Map<String, Object> item = itemsOf.getOrDefault(code, new HashMap<>()).get(key);
			if (item == null || topic.isEmpty()) return -1;
			int last = -1;
			for (int i = 0; i < perDay.size(); i++) {
				for (Slot s : perDay.get(i)) {
					if (!code.equals(s.code) || !key.equals(s.itemKey) || "FINAL_CHECK".equals(s.kind)) continue;
					String range = shownRange(s);
					if (tocUnitsInRange(item.get("toc"), unitRange(range)).contains(topic) || pagesTouch(item.get("toc"), range, topic)) last = i;
				}
			}
			return last;
		}
	 
		private static Map<String, Object> slotRow(Slot s, Map<String, Map<String, Map<String, Object>>> itemsOf, Map<?, ?> labels) {
			if (s.seedId != null) {                                      // 제안 칸은 항목이 아니라 제안의 제목을 쓴다
				Map<String, Object> r = new LinkedHashMap<>();
				r.put("subject", s.code);
				r.put("itemKey", null);
				r.put("itemType", null);
				r.put("title", s.suggestTitle);
				r.put("minutes", s.minutes);
				r.put("fixed", false);
				r.put("seedId", s.seedId);
				return r;
			}
			Map<String, Object> item = itemsOf.getOrDefault(s.code, new HashMap<>()).get(s.itemKey);
			String title;
			boolean hasProblem = false;                                      // 문제풀이가 있는 할 일인지 (동사가 "풀기"이고 시험 직전 복습이 아닐 때)
			if (s.itemKey.isEmpty()) {
				title = SUBJECT_NAME.get(s.code) + " 공부";
			} else {
				Object lv = labels.get(s.itemKey);
				String label = lv instanceof Map ? text(((Map<?, ?>) lv).get("label")) : "";
				String verb = lv instanceof Map ? text(((Map<?, ?>) lv).get("verb")) : "";
				if (label.isEmpty()) label = item == null ? s.itemKey : text(item.get("name"));
				if (verb.isEmpty()) verb = (item != null && "LECTURE".equals(text(item.get("itemType")))) ? "듣기" : "정리";
				boolean review = "FINAL_CHECK".equals(s.kind);
				hasProblem = "풀기".equals(verb) && !review;
				String shown = shownRange(s);
				if (!review && !shown.isEmpty()) shown += rangeNote(s, label, shown.length() + verb.length() + 2);
				String tail = review ? " 복습" : (shown.isEmpty() ? "" : " " + shown) + " " + verb;
				if (label.length() + tail.length() > TITLE_MAX) {                // 30자를 넘으면 이름을 줄인다
					label = label.substring(0, Math.max(1, Math.min(label.length(), TITLE_MAX - tail.length())));
				}
				title = label + tail;
			}
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("subject", s.code);
			row.put("itemKey", s.itemKey.isEmpty() ? null : s.itemKey);
			row.put("itemType", item == null ? null : item.get("itemType"));
			row.put("title", title);
			row.put("hasProblem", hasProblem);
			row.put("minutes", s.minutes);
			row.put("fixed", s.fixed);
			row.put("groupKey", s.itemKey.isEmpty() ? null : slotKey(s));   // 할 일 설명(이유·태그·단계)을 같이 쓰는 묶음: 과목|구간|항목
			return row;
		}
	 
		/**
		 * 코드 배분 2단계. allocateDays 결과의 날짜별 과목 분을 항목별 할 일(slots)로 쪼갠다.
		 * body: allocateDays 입력 + labels({ itemKey: { label, verb } }) + lend(false면 과목끼리 시간을 나눠 쓰지 않는다).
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
	 
			List<Map<String, Object>> allSug = new ArrayList<>();
			if (body.get("suggestions") instanceof List) {
				for (Object o : (List<?>) body.get("suggestions")) allSug.add((Map<String, Object>) o);
			}
	 
			// 1) 날짜·과목마다 슬롯 만들기: 고정 인강이 먼저 자리를 잡고, 남은 분은 구간마다 모아 fillSection이 항목에 나눈다
			List<List<Slot>> perDay = new ArrayList<>();
			Map<String, List<Room>> roomsOf = new LinkedHashMap<>();               // "과목|구간 번호" → 날짜별 남은 분
			Map<String, Integer> lectureCount = new HashMap<>();                   // 인강마다 이 구간에 넣은 날 수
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
						int[] lr = sliceRange(s.range);
						int lectureTotal = lr != null ? lr[1] - lr[0] + 1 : scopeAmount(s.range) == 1 ? 1 : 0;
						if (lectureTotal > 0 && lectureCount.merge(slotKey(s), 1, Integer::sum) > lectureTotal) {   // 이 구간에 들을 강의를 다 들었다
							continue;                                    // 이 시간은 다른 항목이 쓰거나 남는 시간이 된다
						}
						lectureSum += s.minutes;
						slots.add(s);
					}
	 
					boolean hasItem = false;                             // 고정 인강 말고 나눠 줄 항목이 있는지
					if (sec.get("allocations") instanceof List) {
						for (Object a : (List<?>) sec.get("allocations")) {
							Map<?, ?> am = (Map<?, ?>) a;
							String key = text(am.get("itemKey"));
							if (check || !isFixedLecture(its.get(key))) hasItem = true;
						}
					}
					int rest = total - lectureSum;
					if (rest <= 0) continue;
					if (!hasItem) {
						Slot g = new Slot();
						g.code = code;
						g.minutes = rest;
						slots.add(g);
					} else {
						Room room = new Room();
						room.day = day;
						room.minutes = rest;
						room.slots = slots;
						room.eve = Boolean.TRUE.equals(row.get("eve"));
						roomsOf.computeIfAbsent(code + "|" + intOf(sec.get("sectionNo")), k -> new ArrayList<>()).add(room);
					}
				}
				perDay.add(slots);
			}
	 
			for (Map.Entry<String, List<Room>> e : roomsOf.entrySet()) {
				String code = e.getKey().substring(0, e.getKey().indexOf('|'));
				Map<String, Object> sec = sectionContaining(sectionsOf.get(code), e.getValue().get(0).day);
				fillSection(code, sec, e.getValue(), itemsOf.getOrDefault(code, new HashMap<>()), sectionsOf.get(code));
			}
	 
			// 2) 구간 범위 자르기
			cutRanges(perDay, itemsOf, "");
	 
			// 2-2) 남는 시간에 제안을 먼저 넣고, 그래도 남으면 같은 날 모자란 과목에 준다 (과목별 플랜을 보여 줄 때는 lend = false라 주지 않는다)
			placeSuggestions(allSug, days, perDay, sectionsOf, itemsOf);
			if (!Boolean.FALSE.equals(body.get("lend"))) {
				for (String k : lendSpare(days, perDay, sectionsOf, itemsOf)) {
					refill(k.substring(0, k.indexOf('|')), Integer.parseInt(k.substring(k.indexOf('|') + 1)), days, perDay, allSug, sectionsOf, itemsOf);
				}
			}
	 
			// 3) 제목 만들기
			int count = 0, sugCount = 0, spareSum = 0, spareDays = 0;
			Map<String, Integer> totals = new LinkedHashMap<>();             // 과목마다 실제로 배정한 분 (allocateDays의 상한 합계를 대신한다)
			for (Object c : ((Map<?, ?>) result.get("totals")).keySet()) totals.put(text(c), 0);
			for (int i = 0; i < days.size(); i++) {
				Map<String, List<Slot>> byCode = new LinkedHashMap<>();
				for (Object c : ((Map<?, ?>) days.get(i).get("minutes")).keySet()) byCode.put(text(c), new ArrayList<>());   // 과목 순서 유지
				for (Slot s : perDay.get(i)) byCode.computeIfAbsent(s.code, c -> new ArrayList<>()).add(s);
	 
				List<Map<String, Object>> out = new ArrayList<>();
				for (List<Slot> g : byCode.values()) {
					for (Slot s : g) out.add(slotRow(s, itemsOf, labels));
				}
				Map<String, Object> row = days.get(i);
				row.put("slots", out);
				row.remove("lectures");                                  // 고정 인강은 이제 slots에 들어 있다
				int planned = 0;
				for (Slot s : perDay.get(i)) {
					planned += s.minutes;
					totals.merge(s.code, s.minutes, Integer::sum);
				}
				int spare = Math.max(0, intOf(row.get("available")) - planned);
				row.put("spare", spare);                                 // 그날 남는 시간
				spareSum += spare;
				if (spare > 0) spareDays++;
				for (Map<String, Object> r : out) {
					if (r.get("seedId") != null) sugCount++; else count++;
				}
			}
	 
			result.put("totals", totals);
			Map<String, Object> spareInfo = new LinkedHashMap<>();
			spareInfo.put("minutes", spareSum);
			spareInfo.put("days", spareDays);                            // 시간이 남는 날 수
			result.put("spare", spareInfo);
	 
			Map<String, Object> taskCount = new LinkedHashMap<>();
			taskCount.put("mine", count);
			taskCount.put("suggest", sugCount);                          // 일정에 들어간 제안 칸(할 일) 수
			Set<String> placed = new HashSet<>();                         // 일정에 한 번이라도 들어간 제안
			for (Map<String, Object> d : days) {
				for (Map<String, Object> r : (List<Map<String, Object>>) d.get("slots")) {
					if (r.get("seedId") != null) placed.add(text(r.get("seedId")));
				}
			}
			taskCount.put("suggestAdded", placed.size());                // 추천으로 일정에 들어간 제안 수
			taskCount.put("suggestOffered", allSug.size() - placed.size());   // 제안 칸에만 둔 제안 수
			result.put("taskCount", taskCount);
			return result;
		}
	 
		
		@Override
		@Transactional(rollbackFor = Exception.class)
		public Map<String, Object> confirm(Map<String, Object> req, Long memberId, String planType) throws Exception {
			checkPlanType(planType);
			Map<String, Object> body = (Map<String, Object>) req.get("body");
			Map<String, Object> result = (Map<String, Object>) req.get("result");
			if (body == null || result == null
					|| !(body.get("subjects") instanceof List) || ((List<?>) body.get("subjects")).isEmpty()
					|| !(result.get("days") instanceof List)) {
				throw new IllegalArgumentException("초안이 없어요");
			}

			// 크레딧을 맨 먼저 받는다: 회원 행을 잠가서 [확인]을 두 번 눌러도 차례로 처리되고,
			// 두 번째 요청은 아래 진행 중 플랜 확인에서 막힌다. 저장이 실패하면 차감도 함께 취소된다
			planCreditService.chargePlanSave(memberId);

			// 같은 종류의 진행 중 플랜이 있으면 만들 수 없다 (내신, 정시는 하나씩 따로)
			if (planRepository.existsByMember_MemberIdAndPlanTypeAndStatus(
			        memberId, planType, "ACTIVE")) {

			    throw new IllegalStateException("이미 진행 중인 플랜이 있어요");
			}

			// 레벨테스트 반영 여부 확인
			if (req.get("appliedData") instanceof Map) {
			    body.put("appliedData", req.get("appliedData"));
			}

			// 레벨테스트 학습 제안 원본 검증
			validateLevelTestSuggestions(
			        body,
			        result,
			        memberId,
			        planType
			);

			List<Map<String, Object>> subjects =
			        (List<Map<String, Object>>) body.get("subjects");
			LocalDate start = null, end = null;
			Map<String, Integer> ratio = new LinkedHashMap<>();
			// 로드맵 목표: 1단계에서 고른 목표 학교와 목표 등급 (로드맵 반영을 끄면 null, 저장하지 않는다)
			PlanRoadmapService.Goal goal = planRoadmapService.goalOf(req, memberId, planType);
	 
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
						.targetGrade(goal == null ? null : goal.subjects.get(code))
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
							.toc(it.get("toc") == null ? null : json(it.get("toc")))      // 직접 적거나 사진에서 읽은 목차
							.sortNo(sort++)
							.build());
					itemIdByKey.put(code + "|" + text(it.get("itemKey")), saved.getItemId());
				}
			}
	 
			// 2) 플랜 본체
			// 플랜 이름: 학생이 적은 이름. 비우면 기본 이름 ("내신 플랜 12/8", "정시 플랜 12/8")
			String planName = text(req.get("planName"));
			if (planName.length() > MAX_PLAN_NAME) {
				throw new IllegalArgumentException("플랜 이름이 너무 깁니다");
			}
			if (planName.isEmpty()) {
				planName = ("JEONGSI".equals(planType) ? "정시 플랜 " : "내신 플랜 ") + start.getMonthValue() + "/" + start.getDayOfMonth();
			}
			Map<String, Object> dm = body.get("dayMinutes") instanceof Map ? (Map<String, Object>) body.get("dayMinutes") : new HashMap<>();
			Map<String, Object> excluded = new LinkedHashMap<>();
			excluded.put("weekdays", body.get("offWeekdays"));
			excluded.put("ranges", body.get("offRanges"));
	 
			Plan plan = Plan.builder()
					.member(Member.builder().memberId(memberId).build())
					.planType(planType)
					.name(planName)
					.status("ACTIVE")
					.startDate(start)
					.endDate(end)
					.endExam(req.get("endExamId") == null ? null : ExamSchedule.builder().scheduleId(((Number) req.get("endExamId")).longValue()).build())
					.roadmap(goal == null ? null : goal.roadmap)
					.gradeTarget(goal == null ? null : goal.gradeTarget)
					.monMinutes(intOf(dm.get("월"))).tueMinutes(intOf(dm.get("화"))).wedMinutes(intOf(dm.get("수")))
					.thuMinutes(intOf(dm.get("목"))).friMinutes(intOf(dm.get("금")))
					.satMinutes(intOf(dm.get("토"))).sunMinutes(intOf(dm.get("일")))
					.ratioPct(json(ratio))
					.aiRatioPct(json(req.get("aiRatioPct")))
					.aiSummary(req.get("aiSummary") == null ? null : text(req.get("aiSummary")))
					.excludedDates(json(excluded))
					.appliedData(appliedDataOf(req.get("appliedData"), planType))
					.korSubjectPlan(spByCode.get("KOREAN"))
					.engSubjectPlan(spByCode.get("ENGLISH"))
					.mathSubjectPlan(spByCode.get("MATH"))
					.build();
			plan = planRepository.save(plan);
			// 제안 저장: 일정에 들어간 제안(칸이 있는 것)은 기간과 분을 채우고 ADDED로 둔다. study가 이 제안을 가리키므로 먼저 저장한다
			Map<String, LocalDate[]> sgRange = new HashMap<>();
			Map<String, Integer> sgSum = new HashMap<>();
			for (Map<String, Object> day : (List<Map<String, Object>>) result.get("days")) {
				if (!(day.get("slots") instanceof List)) continue;
				LocalDate d = LocalDate.parse(text(day.get("date")));
				for (Map<String, Object> slot : (List<Map<String, Object>>) day.get("slots")) {
					String seed = text(slot.get("seedId"));
					if (seed.isEmpty()) continue;
					LocalDate[] r = sgRange.computeIfAbsent(seed, k -> new LocalDate[] { d, d });
					if (d.isBefore(r[0])) r[0] = d;
					if (d.isAfter(r[1])) r[1] = d;
					sgSum.merge(seed, intOf(slot.get("minutes")), Integer::sum);
				}
			}
			Map<String, PlanSuggestion> sgBySeed = new HashMap<>();
			Map<String, Map<String, Object>> sgRawBySeed = new HashMap<>();   // 제안의 이유·태그·단계를 제안 할 일(study)에 복사하려고 둔다
			if (result.get("suggestions") instanceof List) {
				for (Map<String, Object> sg : (List<Map<String, Object>>) result.get("suggestions")) {
					SubjectPlan sp = spByCode.get(text(sg.get("subject")));
					if (sp == null) continue;
					String seed = text(sg.get("seedId"));

					boolean isLevelTest =
					        "LEVEL_TEST".equals(text(sg.get("originType")));

					Long levelTestSessionId = null;
					Integer levelTestRecommendationNo = null;

					if (isLevelTest) {

					    levelTestSessionId =
					            ((Number) sg.get("levelTestSessionId"))
					                    .longValue();

					    levelTestRecommendationNo =
					            ((Number) sg.get("levelTestRecommendationNo"))
					                    .intValue();
					}

					boolean isJokbo = "NAESIN".equals(planType) && "JOKBO".equals(text(sg.get("originType")));
					boolean isWeak = "JEONGSI".equals(planType) && PlanWeakService.ORIGIN.equals(text(sg.get("originType")));
					boolean isSimilar = "JEONGSI".equals(planType) && PlanSimilarService.ORIGIN.equals(text(sg.get("originType")));

					PlanSuggestion ps = PlanSuggestion.builder()
					        .subjectPlan(sp)

					        .originType(isLevelTest
					                ? "LEVEL_TEST" : isJokbo ? "JOKBO" : isWeak ? PlanWeakService.ORIGIN : isSimilar ? PlanSimilarService.ORIGIN : "SCOPE")

					        // 족보에 자주 나온 유형. 개념 카드를 만들 때 쓴다 (jokboKindsOf)
					        .concept(isJokbo && sg.get("jokboKinds") instanceof List
					                ? json(Map.of("jokboKinds", sg.get("jokboKinds")))
					                // 유사 문제: 다시 볼 오답노트. 개념 카드를 만들 때 문제를 읽어 카드의 sources로 옮긴다
					                : isSimilar && sg.get("wrongNoteIds") instanceof List
					                ? json(Map.of("wrongNoteIds", sg.get("wrongNoteIds"))) : null)

					        .levelTestSessionId(levelTestSessionId)

					        .levelTestRecommendationNo(
					                levelTestRecommendationNo)

					        .title(text(sg.get("title")))

					        .reason(sg.get("reason") == null
					                ? null : text(sg.get("reason")))

					        .steps(json(sg.get("steps")))

					        .estMinutes(isLevelTest
					                ? Integer.valueOf(intOf(sg.get("estMinutes")))
					                : null)

					        .status("OFFERED")

					        .build();
					sgRawBySeed.put(seed, sg);
					LocalDate[] r = sgRange.get(seed);
					if (r != null) {
						ps.setStartDate(r[0]);
						ps.setEndDate(r[1]);
						ps.setEstMinutes(sgSum.get(seed));
						ps.setStatus("ADDED");
					}
					sgBySeed.put(seed, planSuggestionRepository.save(ps));
				}
			}
	 
			// 3) 날짜별 할 일 (내 학습 슬롯)
			List<Study> studies = new ArrayList<>();
			for (Map<String, Object> day : (List<Map<String, Object>>) result.get("days")) {
				if (!(day.get("slots") instanceof List)) continue;
				LocalDate d = LocalDate.parse(text(day.get("date")));
				for (Map<String, Object> slot : (List<Map<String, Object>>) day.get("slots")) {
					String code = text(slot.get("subject"));
					String seed = text(slot.get("seedId"));
					if (!seed.isEmpty()) {                       // 제안 칸: 제안과 연결해서 저장한다
						PlanSuggestion ps = sgBySeed.get(seed);

						if (ps == null) {
						    throw new IllegalArgumentException(
						            "제안을 찾을 수 없어요: " + seed
						    );
						}

						// 학습 일정과 학습 제안의 과목 일치 여부 확인
						if (spByCode.get(code) == null
						        || !ps.getSubjectPlan().getSubjectPlanId().equals(
						                spByCode.get(code).getSubjectPlanId())) {

						    throw new IllegalArgumentException(
						            "학습 제안과 학습 일정의 과목이 일치하지 않습니다."
						    );
						}

						// 레벨테스트 학습 일정 검증
						if ("LEVEL_TEST".equals(ps.getOriginType())) {

						    Map<String, Object> original =
						            sgRawBySeed.get(seed);

						    if (intOf(slot.get("minutes"))
						            != intOf(original.get("estMinutes"))
						            || !sgSum.get(seed).equals(
						                    Integer.valueOf(intOf(original.get("estMinutes"))))) {

						        throw new IllegalArgumentException(
						                "레벨테스트 학습 배정 시간이 올바르지 않습니다."
						        );
						    }

						    if (d.isBefore(start)
						            || d.isAfter(end)
						            || d.isBefore(LocalDate.now())) {

						        throw new IllegalArgumentException(
						                "레벨테스트 학습 배정 날짜가 올바르지 않습니다."
						        );
						    }

						    // 원본 학습 제목 사용
						    slot.put("title", ps.getTitle());
						}

						studies.add(Study.builder()
								.studyGroupId(ps.getSuggestId())          // 항목 id와 겹칠 수 있어 source_suggest_id로 구분한다
								.plan(plan)
								.subjectPlan(spByCode.get(code))
								.category("SUGGEST")
								.title(text(slot.get("title")))
								.studyDate(d)
								.estMinutes(intOf(slot.get("minutes")))
								.sourceSuggest(ps)
								.reason(ps.getReason())                             // 제안 테이블에는 태그 칸이 없어서 study에 복사한다
								.reasonTags(json(sgRawBySeed.get(seed).get("tags")))
								.steps(ps.getSteps())
								.build());
						continue;
					}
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
							.hasProblem(Boolean.TRUE.equals(slot.get("hasProblem")))
							.title(text(slot.get("title")))
							.studyDate(d)
							.estMinutes(intOf(slot.get("minutes")))
							.reason(slot.get("reason") == null ? null : text(slot.get("reason")))   // 할 일 설명 (같은 묶음은 같은 값)
							.reasonTags(json(slot.get("reasonTags")))
							.steps(json(slot.get("steps")))
							.build());
				}
			}
			studyRepository.saveAll(studies);
	 
	 
			Map<String, Object> out = new HashMap<>();
			out.put("planId", plan.getPlanId());
			out.put("studyCount", studies.size());
			out.put("suggestCount", sgBySeed.size());
			return out;
		}
		
		@Override
		public Map<String, Object> draft(Map<String, Object> body, Long memberId, String planType) throws Exception {
		    return draftInternal(body, memberId, planType);
		}
		
		/**
		 * 레벨테스트 학습 제안을 기존 플랜 학습 제안 형식으로 변환
		 */
		@SuppressWarnings("unchecked")
		private List<Map<String, Object>> buildLevelTestSuggestions(
		        Map<String, Object> body,
		        Long memberId,
		        String planType
		) {

		    List<Map<String, Object>> result = new ArrayList<>();

		    // 1. 로그인 회원이 없는 기존 호출은 제외
		    if (memberId == null) {
		        return result;
		    }

		    // 2. 레벨테스트 반영 여부 확인
		    if (!(body.get("appliedData") instanceof Map)) {
		        return result;
		    }

		    Map<?, ?> appliedData = (Map<?, ?>) body.get("appliedData");

		    if (!Boolean.TRUE.equals(appliedData.get("levelTest"))) {
		        return result;
		    }

		    // 3. 플랜에서 선택한 과목 확인
		    Set<String> selectedSubjects = new HashSet<>();

		    if (body.get("subjects") instanceof List) {

		        for (Object obj : (List<?>) body.get("subjects")) {

		            if (!(obj instanceof Map)) {
		                continue;
		            }

		            Map<?, ?> subject = (Map<?, ?>) obj;

		            selectedSubjects.add(
		                    text(subject.get("subject"))
		            );
		        }
		    }

		    // 4. 반영할 레벨테스트 학년 및 범위 확인
		    if (!(body.get("levelTestSelection") instanceof Map)) {
		        return result;
		    }

		    Map<?, ?> levelTestSelection =
		            (Map<?, ?>) body.get("levelTestSelection");

		    // 5. 로그인 회원의 레벨테스트 학습 제안 조회
		    Map<String, Object> response =
		            levelTestPlanLinkService.getAvailableRecommendations(
		                    memberId,
		                    planType
		            );

		    Object raw = response.get("recommendations");

		    if (!(raw instanceof List)) {
		        return result;
		    }

		    // 6. 학습 제안 형식 변환
		    for (Object obj : (List<?>) raw) {

		        if (!(obj instanceof Map)) {
		            continue;
		        }

		        Map<String, Object> recommendation =
		                (Map<String, Object>) obj;

		        String subjectCode =
		                text(recommendation.get("subjectCode"));

		        // 플랜에서 선택하지 않은 과목은 제외
		        if (!selectedSubjects.contains(subjectCode)) {
		            continue;
		        }

		        // 학년 및 범위가 확인되지 않은 결과는 제외
		        Object selection = levelTestSelection.get(subjectCode);

		        if (!(selection instanceof Map)) {
		            continue;
		        }

		        Map<?, ?> selected = (Map<?, ?>) selection;

		        if (!text(selected.get("gradeLevel")).equals(
		                text(recommendation.get("gradeLevel")))) {
		            continue;
		        }

		        if (!text(selected.get("scope")).equals(
		                text(recommendation.get("scope")))) {
		            continue;
		        }

		        Long sessionId =
		                ((Number) recommendation.get(
		                        "levelTestSessionId")).longValue();

		        Integer recommendationNo =
		                ((Number) recommendation.get(
		                        "levelTestRecommendationNo")).intValue();

		        // 기존 범위 제안과 충돌하지 않는 식별자
		        String seedId =
		                "LT-" + sessionId + "-" + recommendationNo;

		        Map<String, Object> item = new LinkedHashMap<>();

		        item.put("subject", subjectCode);
		        item.put("seedId", seedId);
		        item.put("topic", recommendation.get("unitName"));

		        item.put("recommended", true);

		        item.put("originType", "LEVEL_TEST");
		        item.put("originName", "레벨테스트");

		        item.put("levelTestSessionId", sessionId);
		        item.put("levelTestRecommendationNo", recommendationNo);

		        item.put("priority", recommendation.get("priority"));
		        item.put("gradeLevel", recommendation.get("gradeLevel"));
		        item.put("scope", recommendation.get("scope"));

		        item.put("title", recommendation.get("title"));
		        item.put("reason", recommendation.get("reason"));
		        item.put("estMinutes", recommendation.get("estMinutes"));

		        item.put("tags", List.of("레벨테스트"));
		        item.put("steps", recommendation.get("steps"));

		        result.add(item);
		    }

		    return result;
		}

		/**
		 * 플랜 확정 시 레벨테스트 제안의 원본 정보 검증
		 */
		@SuppressWarnings("unchecked")
		private void validateLevelTestSuggestions(
		        Map<String, Object> body,
		        Map<String, Object> result,
		        Long memberId,
		        String planType
		) {

		    Map<String, Map<String, Object>> validBySeed =
		            new HashMap<>();

		    Set<String> seenSeeds = new HashSet<>();

		    List<Map<String, Object>> verified = new ArrayList<>();

		    Object raw = result.get("suggestions");

		    if (!(raw instanceof List)) {
		        return;
		    }

		    // 회원 본인의 실제 추천 데이터 조회
		    for (Map<String, Object> sg :
		            buildLevelTestSuggestions(body, memberId, planType)) {

		        validBySeed.put(text(sg.get("seedId")), sg);
		    }

		    for (Object obj : (List<?>) raw) {

		        if (!(obj instanceof Map)) {
		            throw new IllegalArgumentException(
		                    "올바르지 않은 학습 제안입니다."
		            );
		        }

		        Map<String, Object> sg =
		                (Map<String, Object>) obj;

		        String seed = text(sg.get("seedId"));
		        String originType = text(sg.get("originType"));

		        if (seed.isEmpty() || !seenSeeds.add(seed)) {

		            throw new IllegalArgumentException(
		                    "학습 제안 식별자가 없거나 중복되었습니다."
		            );
		        }

		        boolean isLevelTest =
		                seed.startsWith("LT-")
		                || "LEVEL_TEST".equals(originType)
		                || sg.get("levelTestSessionId") != null
		                || sg.get("levelTestRecommendationNo") != null;

		        // 기존 범위 제안 유지
		        if (!isLevelTest) {
		            verified.add(sg);
		            continue;
		        }

		        // 실제 레벨테스트 원본 확인
		        Map<String, Object> original =
		                validBySeed.get(seed);

		        if (original == null) {

		            throw new IllegalArgumentException(
		                    "유효하지 않은 레벨테스트 학습 제안입니다."
		            );
		        }

		        if (!text(original.get("subject")).equals(
		                text(sg.get("subject")))) {

		            throw new IllegalArgumentException(
		                    "레벨테스트 학습 제안의 과목이 일치하지 않습니다."
		            );
		        }

		        if (!text(original.get("levelTestSessionId")).equals(
		                text(sg.get("levelTestSessionId")))
		                || !text(original.get("levelTestRecommendationNo")).equals(
		                text(sg.get("levelTestRecommendationNo")))) {

		            throw new IllegalArgumentException(
		                    "레벨테스트 원본 정보가 일치하지 않습니다."
		            );
		        }

		        // 프론트에서 받은 값 대신 서버의 원본 데이터 사용
		        verified.add(new LinkedHashMap<>(original));
		    }

		    result.put("suggestions", verified);
		}
}
