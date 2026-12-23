package com.nabi.service.plan;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.Member;
import com.nabi.entity.PlanSuggestion;
import com.nabi.entity.Study;
import com.nabi.entity.StudyAnswer;
import com.nabi.entity.StudyAttempt;
import com.nabi.entity.StudyProblem;
import com.nabi.entity.WrongNote;
import com.nabi.repository.StudyAnswerRepository;
import com.nabi.repository.StudyAttemptRepository;
import com.nabi.repository.StudyProblemRepository;
import com.nabi.repository.StudyRepository;
import com.nabi.util.PythonClient;

@Service
public class PlanStudyServiceImpl implements PlanStudyService {

	@Autowired
	private PlanMakeService planMakeService;

	@Autowired
	private PythonClient pythonClient;

	@Autowired
	private PlanCreditService planCreditService;

	@Autowired
	private StudyRepository studyRepository;

	@Autowired
	private StudyProblemRepository studyProblemRepository;

	@Autowired
	private StudyAttemptRepository studyAttemptRepository;

	@Autowired
	private StudyAnswerRepository studyAnswerRepository;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@PersistenceContext
	private EntityManager em;

	private static final ObjectMapper OM = new ObjectMapper();
	private static final String ATTEMPT_FIRST = "FIRST";
	private static final String ATTEMPT_RETRY = "RETRY";

	private static String json(Object o) throws Exception {
		return o == null ? null : OM.writeValueAsString(o);
	}

	// 요청 하나 동안 같은 영속성 컨텍스트를 쓰므로(open-in-view), 다른 요청이 저장한 개념 카드는 DB에서 다시 읽어야 보인다
	private PlanSuggestion freshSuggest(Study study) {
		PlanSuggestion ps = study.getSourceSuggest();
		em.refresh(ps);
		return ps;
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

	// 화면 공통 머리: 테마·제목·날짜
	private static Map<String, Object> head(Study study) {
		String code = study.getSubjectPlan().getSubjectCode().getSubjectCode();
		Map<String, Object> o = new LinkedHashMap<>();
		o.put("studyId", study.getStudyId());
		o.put("planType", study.getPlan().getPlanType());
		o.put("subject", code);
		o.put("area", PlanMakeServiceImpl.areaName(code, study.getPlan().getPlanType()));
		o.put("title", study.getTitle());
		o.put("studyDate", study.getStudyDate());
		return o;
	}

	private static final String ORIGIN_EXAMPLE = "EXAMPLE";

	// ───────── 학습 세트: 개념 카드 + 예제 5문제 (크레딧 한 번) ─────────

	// 세트 하나를 만드는 일. 개념 카드를 먼저 만들고 이어서 문제를 만든다. [학습 시작]은 둘 다 끝날 때까지 기다린다
	private static class SetJob {
		final CompletableFuture<Boolean> concept = new CompletableFuture<>();   // 값: 카드를 이번에 새로 만들었는지
		final CompletableFuture<Void> problems = new CompletableFuture<>();
	}

	// 같은 제안의 세트를 동시에 두 번 만들지 않게 (두 번 누름, StrictMode). 키는 suggestId (한 제안은 할 일 하나)
	private static final Map<Long, SetJob> SET_JOBS = new ConcurrentHashMap<>();

	// 문제를 만드는 스레드 (학생이 기다리다 화면을 나가도 끝까지 만든다). 로그인 정보를 넘겨서 AI 호출 기록에 회원이 남게 한다
	private static final ExecutorService SET_EXEC = new DelegatingSecurityContextExecutorService(
			Executors.newFixedThreadPool(4, r -> {
				Thread t = new Thread(r, "plan-study-set");
				t.setDaemon(true);
				return t;
			}));

	private static class SetInfo {
		Long suggestId;
		boolean conceptMade;
		boolean problemsMade;
		boolean active;
	}

	// 트랜잭션 안에서 부른다
	private SetInfo setInfo(Study study) {
		SetInfo info = new SetInfo();
		PlanSuggestion ps = freshSuggest(study);
		info.suggestId = ps.getSuggestId();
		info.conceptMade = ps.getConceptCreatedAt() != null;
		info.problemsMade = !studyProblemRepository.findByStudy_StudyIdAndOriginOrderByProblemNo(study.getStudyId(), ORIGIN_EXAMPLE).isEmpty();
		info.active = "ACTIVE".equals(study.getPlan().getStatus());
		return info;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> setState(Long memberId, Long studyId) throws Exception {
		Study study = suggestStudyOf(memberId, studyId);
		SetInfo info = setInfo(study);
		boolean making = SET_JOBS.containsKey(info.suggestId);
		boolean done = info.conceptMade && info.problemsMade;
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("made", info.conceptMade);                        // 개념 카드
		out.put("problemsMade", info.problemsMade);
		out.put("making", making);                                // 지금 만드는 중
		out.put("canMake", info.active);
		out.put("needCredit", !done && !making && info.active
				&& planCreditService.needsSuggestCharge(memberId, info.suggestId, info.conceptMade));
		out.put("planType", study.getPlan().getPlanType());
		out.put("title", study.getTitle());
		return out;
	}

	@Override
	public boolean startSet(Long memberId, Long studyId) throws Exception {
		SetJob job = beginSet(memberId, studyId, true);
		if (job == null) return false;
		try {
			boolean created = job.concept.get(3, TimeUnit.MINUTES);
			job.problems.get(5, TimeUnit.MINUTES);   // 개념 카드는 문제까지 다 만든 뒤에 보여 준다
			return created;
		} catch (ExecutionException e) {
			throw unwrap(e);
		}
	}

	// 세트에서 없는 것을 만든다. 이미 다 있으면 null, 다른 요청이 만드는 중이면 그 일을 돌려준다
	// allowCharge가 false면 새로 차감해야 할 때 만들지 않는다 (문제 화면은 차감하지 않고, 끝맺지 못한 세트만 이어 만든다)
	private SetJob beginSet(Long memberId, Long studyId, boolean allowCharge) throws Exception {
		TransactionTemplate tx = new TransactionTemplate(transactionManager);
		SetInfo first = tx.execute(s -> setInfo(suggestStudyOf(memberId, studyId)));   // 본인 할 일인지도 여기서 본다
		if (first.conceptMade && first.problemsMade) return null;
		Long suggestId = first.suggestId;
		SetJob mine = new SetJob();
		SetJob running = SET_JOBS.putIfAbsent(suggestId, mine);
		if (running != null) return running;

		String key = null;
		try {
			SetInfo info = tx.execute(s -> setInfo(suggestStudy(studyId)));   // 차례를 얻는 사이 다른 요청이 끝냈을 수 있다
			if (info.conceptMade && info.problemsMade) {
				mine.concept.complete(false);
				mine.problems.complete(null);
				SET_JOBS.remove(suggestId, mine);
				return mine;
			}
			// [끝난 플랜] 이미 만든 것은 볼 수 있지만, 끝난 플랜에서 AI로 새로 만들지는 않는다
			if (!info.active) throw new IllegalArgumentException("끝난 플랜이라 새로 학습할 수 없어요");
			if (!allowCharge && planCreditService.needsSuggestCharge(memberId, suggestId, info.conceptMade)) {
				throw new IllegalStateException("학습 세트를 다시 시작해야 합니다: " + studyId);
			}
			key = planCreditService.reserveSuggest(memberId, suggestId, info.conceptMade);   // 모자라면 AI를 부르기 전에 402. 이미 냈으면 null
			boolean created = planMakeService.prepareConcept(studyId);
			mine.concept.complete(created);
		} catch (Exception e) {
			refundQuietly(memberId, key);
			SET_JOBS.remove(suggestId, mine);
			mine.concept.completeExceptionally(e);
			mine.problems.completeExceptionally(e);
			throw e;
		}

		// 이어서 문제: 카드와 문제가 모두 저장되면 확정, 문제를 못 만들면 전액 돌려준다
		final String k = key;
		SET_EXEC.execute(() -> {
			try {
				prepareProblems(studyId);
				if (k != null) tx.executeWithoutResult(s -> planCreditService.completeSuggest(memberId, k));
				SET_JOBS.remove(suggestId, mine);   // 기다리던 요청이 깨어나 상태를 볼 때 '만드는 중'이 아니게 먼저 뺀다
				mine.problems.complete(null);
			} catch (Exception e) {
				System.out.println("[set] study " + studyId + " 문제 만들기 실패: " + e.getMessage());
				refundQuietly(memberId, k);
				SET_JOBS.remove(suggestId, mine);
				mine.problems.completeExceptionally(e);
			} finally {
				SET_JOBS.remove(suggestId, mine);
			}
		});
		return mine;
	}

	// 못 돌려줘도 차감이 남아 있어 다음에 시작할 때 이어 쓴다
	private void refundQuietly(Long memberId, String key) {
		if (key == null) return;
		try {
			planCreditService.refundSuggest(memberId, key);
		} catch (Exception re) {
			System.out.println("[set] 크레딧 환불 실패 " + key + ": " + re.getMessage());
		}
	}

	private static Exception unwrap(ExecutionException e) {
		return e.getCause() instanceof Exception ? (Exception) e.getCause() : e;
	}
	// 같은 할 일의 문제를 동시에 두 번 만들지 않게 (화면이 두 번 부르는 경우: StrictMode, 새로고침)
	private static final Map<Long, CompletableFuture<Void>> GENERATING = new ConcurrentHashMap<>();

	@Override
	public boolean prepareProblems(Long studyId) throws Exception {
		long t0 = System.currentTimeMillis();
		TransactionTemplate tx = new TransactionTemplate(transactionManager);
		// 1) 준비: 저장된 문제가 있으면 할 일 없음
		Map<String, Object> body = tx.execute(s -> {
			try {
				Study study = suggestStudy(studyId);
				if (!studyProblemRepository.findByStudy_StudyIdAndOriginOrderByProblemNo(studyId, ORIGIN_EXAMPLE).isEmpty()) return null;
				// [끝난 플랜] 이미 만든 문제는 다시 풀 수 있지만, 끝난 플랜에서 AI로 새로 만들지는 않는다
				if (!"ACTIVE".equals(study.getPlan().getStatus())) throw new IllegalArgumentException("끝난 플랜이라 새로 학습할 수 없어요");
				// 문제 설계가 개념 카드에 있어서 카드가 먼저다 (세트는 beginSet이 카드부터 만든다)
				if (freshSuggest(study).getConceptCreatedAt() == null) throw new IllegalStateException("개념 카드가 아직 없습니다: " + studyId);
				return problemsBody(study);
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		});
		if (body == null) return false;
		// 2) 만들기: Python 호출(약 25초)은 트랜잭션 밖에서. 이미 만드는 중이면 그 결과를 기다린다
		CompletableFuture<Void> mine = new CompletableFuture<>();
		CompletableFuture<Void> running = GENERATING.putIfAbsent(studyId, mine);
		if (running != null) {
			running.get(5, TimeUnit.MINUTES);
			return false;
		}
		try {
			Map<String, Object> res = pythonClient.post(PlanAiFeature.STUDY, "/problems", body);
			System.out.println("[problems] study " + studyId + " python " + (System.currentTimeMillis() - t0)
					+ "ms, 검증 불일치 " + res.get("verifyMismatch") + ", usage " + res.get("usage"));
			// 3) 저장: 짧은 트랜잭션으로 바로 커밋해야 기다리던 요청이 저장본을 읽는다
			tx.executeWithoutResult(s -> saveProblems(studyId, (List<Map<String, Object>>) res.get("qs")));
			mine.complete(null);
			return true;
		} catch (Exception e) {
			mine.completeExceptionally(e);
			throw e;
		} finally {
			GENERATING.remove(studyId);
		}
	}

	@Override
	public Map<String, Object> getProblems(Long memberId, Long studyId) throws Exception {
		TransactionTemplate tx = new TransactionTemplate(transactionManager);
		// 문제는 [학습 시작] 때 카드와 함께 만든다. 아직 만드는 중이면 끝날 때까지 기다리고,
		// 서버가 멈춰 끝맺지 못한 세트면 새로 차감하지 않고 이어 만든다 (본인 할 일인지는 beginSet이 본다)
		SetJob job = beginSet(memberId, studyId, false);
		boolean created = job != null;
		if (job != null) {
			try {
				job.problems.get(5, TimeUnit.MINUTES);
			} catch (ExecutionException e) {
				throw unwrap(e);
			}
		}
		// 화면용: 정답·해설·힌트는 빼고 보낸다(채점 전이라서)
		Map<String, Object> out = tx.execute(s -> {
			Study study = suggestStudyOf(memberId, studyId);
			String code = study.getSubjectPlan().getSubjectCode().getSubjectCode();
			Map<String, Object> o = new LinkedHashMap<>();
			o.put("studyId", studyId);
			o.put("planType", study.getPlan().getPlanType());
			o.put("subject", code);
			o.put("area", PlanMakeServiceImpl.areaName(code, study.getPlan().getPlanType()));
			o.put("title", study.getTitle());
			o.put("studyDate", study.getStudyDate());
			List<Map<String, Object>> list = new ArrayList<>();
			for (StudyProblem p : studyProblemRepository.findByStudy_StudyIdAndOriginOrderByProblemNo(studyId, ORIGIN_EXAMPLE)) {
				Map<String, Object> one = new LinkedHashMap<>();
				one.put("studyProblemId", p.getStudyProblemId());
				one.put("no", p.getProblemNo());
				one.put("passage", p.getPassage());
				one.put("q", p.getStem());
				try {
					Map<String, Object> ex = p.getExplanation() == null ? Map.of() : OM.readValue(p.getExplanation(), Map.class);
					one.put("level", ex.get("level"));
					one.put("sub", ex.get("sub"));
					one.put("opts", OM.readValue(p.getChoices(), List.class));
				} catch (Exception e) {
					throw new IllegalStateException(e);
				}
				list.add(one);
			}
			o.put("problems", list);
			o.put("created", created);
			// 이미 제출했으면 화면이 결과로 보낸다 (처음 풀기는 한 번만)
			o.put("submitted", studyAttemptRepository
					.findFirstByStudy_StudyIdAndAttemptTypeAndSubmittedAtIsNotNullOrderByAttemptNoDesc(studyId, ATTEMPT_FIRST).isPresent());
			return o;
		});
		return out;
	}

	// Python /problems 요청 본문: 개념 카드의 함정·요약·문제 설계를 넘긴다
	private Map<String, Object> problemsBody(Study study) throws Exception {
		PlanSuggestion ps = freshSuggest(study);
		Map<String, Object> card = OM.readValue(ps.getConcept(), Map.class);
		String planType = study.getPlan().getPlanType();
		String code = study.getSubjectPlan().getSubjectCode().getSubjectCode();
		List<String> traps = new ArrayList<>();
		for (Object t : (List<?>) card.get("traps")) traps.add(String.valueOf(((List<?>) t).get(0)));
		Map<String, Object> brief = new LinkedHashMap<>();
		for (String k : List.of("title", "lead", "steps", "example")) brief.put(k, card.get(k));
		Member m = study.getPlan().getMember();
		Map<String, Object> py = new HashMap<>();
		py.put("grade", PlanMakeServiceImpl.gradeText(m.getSchoolLevel(), m.getGrade()));
		py.put("subject", code);
		py.put("topic", PlanMakeServiceImpl.topicOf(ps));
		py.put("area", PlanMakeServiceImpl.areaName(code, planType));
		py.put("planType", planType);
		// 유사 문제: 카드에 붙여 둔 틀린 문제와 같은 함정의 새 문제를 만든다 (저장할 때 origin은 그대로 EXAMPLE)
		boolean similar = card.get("sources") instanceof List && !((List<?>) card.get("sources")).isEmpty();
		py.put("purpose", similar ? "SIMILAR" : ORIGIN_EXAMPLE);
		if (similar) py.put("sourceProblems", PlanSimilarServiceImpl.forAi((List<Map<String, Object>>) card.get("sources")));
		py.put("count", 5);
		py.put("trapNames", traps);
		py.put("conceptBrief", brief);
		py.put("plan", card.get("plan"));                         // 예전 카드는 없어서 null → Python이 기본 배치로 만든다
		py.put("hasPassage", !"MATH".equals(code));
		return py;
	}

	// 문제 5개 저장. 정답 번호는 0부터(choices 배열의 칸 번호). 난이도·보기·풀이 근거는 explanation JSON에 둔다
	private void saveProblems(Long studyId, List<Map<String, Object>> qs) {
		Study study = studyRepository.findById(studyId).orElseThrow();
		if (!studyProblemRepository.findByStudy_StudyIdAndOriginOrderByProblemNo(studyId, ORIGIN_EXAMPLE).isEmpty()) return;
		int no = 1;
		for (Map<String, Object> q : qs) {
			Map<String, Object> ex = new LinkedHashMap<>();
			for (String k : List.of("level", "sub", "solve", "why", "wn", "area", "optTraps")) ex.put(k, q.get(k));   // optTraps: 선택지별로 그 답이 나오는 실수(정답·근거 없는 오답은 null)
			List<?> hints = (List<?>) q.get("hints");
			try {
				studyProblemRepository.save(StudyProblem.builder()
						.study(study)
						.problemNo(no++)
						.passage(q.get("passage") == null || String.valueOf(q.get("passage")).isBlank() ? null : String.valueOf(q.get("passage")))
						.stem(String.valueOf(q.get("q")))
						.choices(json(q.get("opts")))
						.correctChoice(((Number) q.get("ans")).intValue())
						.explanation(json(ex))
						.category(String.valueOf(q.get("trap")))      // 함정 이름 (오답 분석·복습 때 쓴다)
						.unitName(q.get("unitName") == null ? null : String.valueOf(q.get("unitName")))   // 학습 단원 (오답노트 unit_name)
						.tip((String) q.get("tip"))
						.hint1(String.valueOf(hints.get(0)))
						.hint2(String.valueOf(hints.get(1)))
						.hint3(String.valueOf(hints.get(2)))
						.origin(ORIGIN_EXAMPLE)
						.build());
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		}
	}

	// ───────── 제출·채점·결과 ─────────

	// 같은 할 일을 동시에 두 번 제출하지 않게 (버튼 두 번 누름)
	private static final Set<Long> SUBMITTING = ConcurrentHashMap.newKeySet();

	@Override
	public Map<String, Object> submit(Long memberId, Long studyId, List<Map<String, Object>> answers, Integer elapsedSec) throws Exception {
		long t0 = System.currentTimeMillis();
		if (!SUBMITTING.add(studyId)) throw new IllegalStateException("이미 제출하고 있어요: " + studyId);
		try {
			TransactionTemplate tx = new TransactionTemplate(transactionManager);
			// 1) 저장·채점: 시도 1건 + 문제마다 답 1건. AI 진단 요청 본문도 여기서 만든다
			Object[] saved = tx.execute(s -> {
				try {
					return saveAttempt(memberId, studyId, answers, elapsedSec);
				} catch (RuntimeException e) {
					throw e;
				} catch (Exception e) {
					throw new IllegalStateException(e);
				}
			});
			if (saved != null) {
				Long attemptId = (Long) saved[0];
				// 2) AI 한 줄 진단(약 3초)은 트랜잭션 밖에서. 실패해도 채점 결과는 그대로 둔다
				String diagnosis = null;
				try {
					long t1 = System.currentTimeMillis();
					Map<String, Object> res = pythonClient.post(PlanAiFeature.STUDY, "/diagnose", (Map<String, Object>) saved[1]);
					diagnosis = (String) res.get("diagnosis");
					System.out.println("[submit] study " + studyId + " 진단 " + (System.currentTimeMillis() - t1)
							+ "ms, fallback " + res.get("fallback") + ", usage " + res.get("usage"));
				} catch (Exception e) {
					System.out.println("[submit] study " + studyId + " 진단 실패: " + e.getMessage());
				}
				final String d = diagnosis;
				if (d != null) {
					tx.executeWithoutResult(s -> studyAttemptRepository.findById(attemptId).ifPresent(a -> a.setAiDiagnosis(d)));
				}
			}
			Map<String, Object> out = getResult(memberId, studyId);
			System.out.println("[submit] study " + studyId + (saved == null ? " 이미 제출됨" : " 저장") + " 전체 "
					+ (System.currentTimeMillis() - t0) + "ms");
			return out;
		} finally {
			SUBMITTING.remove(studyId);
		}
	}

	// 처음 풀기를 저장하고 채점한다. 이미 제출했으면 null. 반환: {attemptId, 진단 요청 본문}
	private Object[] saveAttempt(Long memberId, Long studyId, List<Map<String, Object>> answers, Integer elapsedSec) throws Exception {
		Study study = suggestStudyOf(memberId, studyId);
		if (studyAttemptRepository.findFirstByStudy_StudyIdAndAttemptTypeAndSubmittedAtIsNotNullOrderByAttemptNoDesc(studyId, ATTEMPT_FIRST).isPresent()) {
			return null;
		}
		List<StudyProblem> problems = studyProblemRepository.findByStudy_StudyIdAndOriginOrderByProblemNo(studyId, ORIGIN_EXAMPLE);
		if (problems.isEmpty()) throw new IllegalArgumentException("문제가 아직 없습니다: " + studyId);

		// 보낸 답: studyProblemId → choice (null = 모르겠어요). 이 할 일의 문제가 아니면 거절
		Map<Long, Integer> picks = new HashMap<>();
		Set<Long> ids = new java.util.HashSet<>();
		for (StudyProblem p : problems) ids.add(p.getStudyProblemId());
		for (Map<String, Object> a : answers == null ? List.<Map<String, Object>>of() : answers) {
			Long pid = ((Number) a.get("studyProblemId")).longValue();
			if (!ids.contains(pid)) throw new IllegalArgumentException("이 할 일의 문제가 아닙니다: " + pid);
			Object c = a.get("choice");
			picks.put(pid, c == null ? null : ((Number) c).intValue());
		}

		LocalDateTime now = LocalDateTime.now();
		int sec = elapsedSec == null ? 0 : Math.max(0, Math.min(elapsedSec, 3 * 60 * 60));   // 3시간 넘으면 자른다
		StudyAttempt attempt = studyAttemptRepository.save(StudyAttempt.builder()
				.study(study)
				.attemptType(ATTEMPT_FIRST)
				.attemptNo(1)
				.startedAt(now.minusSeconds(sec))
				.submittedAt(now)
				.build());

		List<Map<String, Object>> items = new ArrayList<>();
		for (StudyProblem p : problems) {
			Long pid = p.getStudyProblemId();
			Integer choice = picks.get(pid);
			int nOpts = OM.readValue(p.getChoices(), List.class).size();
			if (choice != null && (choice < 0 || choice >= nOpts)) throw new IllegalArgumentException("선택지 번호가 올바르지 않습니다: " + choice);
			String status = !picks.containsKey(pid) ? "UNANSWERED"
					: choice == null ? "UNKNOWN"
					: choice.equals(p.getCorrectChoice()) ? "CORRECT" : "WRONG";
			boolean correct = "CORRECT".equals(status);
			studyAnswerRepository.save(StudyAnswer.builder()
					.attempt(attempt)
					.studyProblem(p)
					.choice(choice)
					.answerStatus(status)
					.isCorrect(correct)
					.hintLevel(0)
					.inWrongNote(!correct)                          // 틀리거나 모르겠어요·안 푼 문제만 오답노트 후보
					.build());

			Map<String, Object> ex = p.getExplanation() == null ? Map.of() : OM.readValue(p.getExplanation(), Map.class);
			List<?> opts = OM.readValue(p.getChoices(), List.class);
			// 진단에는 확인된 실수만 넘긴다: 고른 선택지에 붙은 실수 이름. 정답은 넘기지 않는다(다시 풀 수 있게)
			Map<String, Object> it = new LinkedHashMap<>();
			it.put("no", p.getProblemNo());
			it.put("level", ex.get("level"));
			it.put("result", status);
			if (!correct) {
				it.put("q", p.getStem());
				it.put("picked", choice == null ? null : String.valueOf(opts.get(choice)));
				it.put("mistake", mistakeOf(ex, choice));
			}
			items.add(it);
		}

		Member m = study.getPlan().getMember();
		Map<String, Object> py = new HashMap<>();
		py.put("grade", PlanMakeServiceImpl.gradeText(m.getSchoolLevel(), m.getGrade()));
		py.put("area", head(study).get("area"));
		py.put("topic", PlanMakeServiceImpl.topicOf(study.getSourceSuggest()));
		py.put("items", items);
		return new Object[] { attempt.getAttemptId(), py };
	}

	// 고른 선택지에 붙은 실수 이름. 모르겠어요·안 풂, 근거 없는 오답, optTraps가 없는 예전 문제는 null
	private static String mistakeOf(Map<String, Object> ex, Integer choice) {
		if (choice == null || !(ex.get("optTraps") instanceof List)) return null;
		List<?> ot = (List<?>) ex.get("optTraps");
		return choice < ot.size() && ot.get(choice) != null ? String.valueOf(ot.get(choice)) : null;
	}

	@Override
	public Map<String, Object> getResult(Long memberId, Long studyId) throws Exception {
		TransactionTemplate tx = new TransactionTemplate(transactionManager);
		tx.setReadOnly(true);
		return tx.execute(s -> {
			try {
				Study study = suggestStudyOf(memberId, studyId);
				Map<String, Object> o = head(study);
				StudyAttempt attempt = studyAttemptRepository
						.findFirstByStudy_StudyIdAndAttemptTypeAndSubmittedAtIsNotNullOrderByAttemptNoDesc(studyId, ATTEMPT_FIRST)
						.orElse(null);
				o.put("submitted", attempt != null);
				if (attempt == null) return o;
				em.refresh(attempt);                                   // 진단은 다른 트랜잭션에서 저장했다
				// 다시 풀기 기록: 문제마다 지금 상태(마지막으로 낸 답)와 처음 맞힌 다시 풀기 회차
				Map<Long, String> nowStatus = new HashMap<>();
				Map<Long, Integer> fixedAt = new HashMap<>();
				for (StudyAnswer r : studyAnswerRepository.findByAttempt_Study_StudyIdAndAttempt_SubmittedAtIsNotNullOrderByAttempt_AttemptId(studyId)) {
					if (r.getAttempt().getAttemptId() < attempt.getAttemptId()) continue;   // 이번 처음 풀기 뒤의 기록만
					Long pid = r.getStudyProblem().getStudyProblemId();
					nowStatus.put(pid, r.getAnswerStatus());
					if (ATTEMPT_RETRY.equals(r.getAttempt().getAttemptType()) && Boolean.TRUE.equals(r.getIsCorrect()))
						fixedAt.putIfAbsent(pid, r.getAttempt().getAttemptNo());
				}
				List<Map<String, Object>> list = new ArrayList<>();
				int correct = 0;
				int nowCorrect = 0;
				for (StudyAnswer a : studyAnswerRepository.findByAttempt_AttemptIdOrderByStudyProblem_ProblemNo(attempt.getAttemptId())) {
					StudyProblem p = a.getStudyProblem();
					Map<String, Object> ex = p.getExplanation() == null ? Map.of() : OM.readValue(p.getExplanation(), Map.class);
					Map<String, Object> one = new LinkedHashMap<>();
					one.put("studyProblemId", p.getStudyProblemId());
					one.put("no", p.getProblemNo());
					one.put("level", ex.get("level"));
					one.put("q", p.getStem());
					one.put("myChoice", a.getChoice());                  // 0부터, null = 모르겠어요·안 풂
					one.put("status", a.getAnswerStatus());              // CORRECT / WRONG / UNKNOWN / UNANSWERED
					one.put("mistake", mistakeOf(ex, a.getChoice()));    // 고른 답이 나오는 실수(확인된 것만). 정답 번호는 보내지 않는다(다시 풀 수 있게)
					one.put("isCorrect", a.getIsCorrect());
					String now = nowStatus.getOrDefault(p.getStudyProblemId(), a.getAnswerStatus());
					one.put("nowStatus", now);                           // 다시 풀기까지 본 지금 상태
					one.put("fixedRetryNo", fixedAt.get(p.getStudyProblemId()));   // 다시 풀기 몇 회째에 맞혔는지 (처음에 맞혔거나 아직 못 맞혔으면 null)
					if (Boolean.TRUE.equals(a.getIsCorrect())) correct++;
					if ("CORRECT".equals(now)) nowCorrect++;
					list.add(one);
				}
				o.put("attemptId", attempt.getAttemptId());
				o.put("total", list.size());
				o.put("correct", correct);                             // 처음 풀기 점수 (진단·통계 기준)
				o.put("nowCorrect", nowCorrect);                       // 다시 풀기까지 맞힌 수
				o.put("remaining", list.size() - nowCorrect);          // 아직 못 맞힌 문제 → 0이 아니면 다시 풀기
				o.put("diagnosis", attempt.getAiDiagnosis());
				o.put("submittedAt", attempt.getSubmittedAt());
				o.put("elapsedSec", java.time.Duration.between(attempt.getStartedAt(), attempt.getSubmittedAt()).getSeconds());
				o.put("items", list);
				return o;
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		});
	}

	// ───────── 다시 풀기 ─────────

	// 마지막으로 제출한 시도에서 맞히지 못한 답 (다시 풀 대상). 제출 전이면 null
	private List<StudyAnswer> retryTargets(Long studyId) {
		StudyAttempt last = studyAttemptRepository.findFirstByStudy_StudyIdAndSubmittedAtIsNotNullOrderByAttemptIdDesc(studyId).orElse(null);
		if (last == null) return null;
		List<StudyAnswer> out = new ArrayList<>();
		for (StudyAnswer a : studyAnswerRepository.findByAttempt_AttemptIdOrderByStudyProblem_ProblemNo(last.getAttemptId())) {
			if (!Boolean.TRUE.equals(a.getIsCorrect())) out.add(a);
		}
		return out;
	}

	@Override
	public Map<String, Object> getRetry(Long memberId, Long studyId) throws Exception {
		TransactionTemplate tx = new TransactionTemplate(transactionManager);
		tx.setReadOnly(true);
		return tx.execute(s -> {
			try {
				Study study = suggestStudyOf(memberId, studyId);
				Map<String, Object> o = head(study);
				List<StudyAnswer> targets = retryTargets(studyId);
				o.put("submitted", targets != null);
				if (targets == null) return o;
				o.put("retryNo", studyAttemptRepository.countByStudy_StudyIdAndAttemptType(studyId, ATTEMPT_RETRY) + 1);
				List<Map<String, Object>> list = new ArrayList<>();
				for (StudyAnswer a : targets) {
					StudyProblem p = a.getStudyProblem();
					Map<String, Object> ex = p.getExplanation() == null ? Map.of() : OM.readValue(p.getExplanation(), Map.class);
					Map<String, Object> one = new LinkedHashMap<>();
					one.put("studyProblemId", p.getStudyProblemId());
					one.put("no", p.getProblemNo());
					one.put("passage", p.getPassage());
					one.put("q", p.getStem());
					one.put("sub", ex.get("sub"));
					one.put("opts", OM.readValue(p.getChoices(), List.class));
					one.put("hints", List.of(p.getHint1(), p.getHint2(), p.getHint3()));   // 정답을 말하지 않게 만든 힌트(화면이 한 단계씩 연다)
					one.put("prevChoice", a.getChoice());                // 지난번에 고른 답(0부터, null = 모르겠어요·안 풂)
					one.put("prevStatus", a.getAnswerStatus());
					one.put("prevMistake", mistakeOf(ex, a.getChoice()));
					list.add(one);
				}
				o.put("problems", list);
				return o;
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		});
	}

	@Override
	public Map<String, Object> submitRetry(Long memberId, Long studyId, List<Map<String, Object>> answers,
			Map<String, Object> hintLevels, Integer elapsedSec) throws Exception {
		if (!SUBMITTING.add(studyId)) throw new IllegalStateException("이미 제출하고 있어요: " + studyId);
		try {
			TransactionTemplate tx = new TransactionTemplate(transactionManager);
			return tx.execute(s -> {
				try {
					Study study = suggestStudyOf(memberId, studyId);
					List<StudyAnswer> targets = retryTargets(studyId);
					if (targets == null || targets.isEmpty()) throw new IllegalArgumentException("다시 풀 문제가 없습니다: " + studyId);
					Map<Long, StudyProblem> byId = new LinkedHashMap<>();
					for (StudyAnswer a : targets) byId.put(a.getStudyProblem().getStudyProblemId(), a.getStudyProblem());

					Map<Long, Integer> picks = new HashMap<>();
					for (Map<String, Object> a : answers == null ? List.<Map<String, Object>>of() : answers) {
						Long pid = ((Number) a.get("studyProblemId")).longValue();
						if (!byId.containsKey(pid)) throw new IllegalArgumentException("다시 풀 문제가 아닙니다: " + pid);
						Object c = a.get("choice");
						picks.put(pid, c == null ? null : ((Number) c).intValue());
					}

					LocalDateTime now = LocalDateTime.now();
					int sec = elapsedSec == null ? 0 : Math.max(0, Math.min(elapsedSec, 3 * 60 * 60));
					long retryNo = studyAttemptRepository.countByStudy_StudyIdAndAttemptType(studyId, ATTEMPT_RETRY) + 1;
					StudyAttempt attempt = studyAttemptRepository.save(StudyAttempt.builder()
							.study(study)
							.attemptType(ATTEMPT_RETRY)
							.attemptNo((int) retryNo)
							.startedAt(now.minusSeconds(sec))
							.submittedAt(now)
							.build());

					List<Map<String, Object>> items = new ArrayList<>();
					int correct = 0;
					for (StudyProblem p : byId.values()) {
						Long pid = p.getStudyProblemId();
						Integer choice = picks.get(pid);
						int nOpts = OM.readValue(p.getChoices(), List.class).size();
						if (choice != null && (choice < 0 || choice >= nOpts)) throw new IllegalArgumentException("선택지 번호가 올바르지 않습니다: " + choice);
						String status = !picks.containsKey(pid) ? "UNANSWERED"
								: choice == null ? "UNKNOWN"
								: choice.equals(p.getCorrectChoice()) ? "CORRECT" : "WRONG";
						boolean ok = "CORRECT".equals(status);
						if (ok) correct++;
						Object h = hintLevels == null ? null : hintLevels.get(String.valueOf(pid));
						int hint = h == null ? 0 : Math.max(0, Math.min(3, ((Number) h).intValue()));
						studyAnswerRepository.save(StudyAnswer.builder()
								.attempt(attempt)
								.studyProblem(p)
								.choice(choice)
								.answerStatus(status)
								.isCorrect(ok)
								.hintLevel(hint)
								.inWrongNote(!ok)
								.build());
						Map<String, Object> ex = p.getExplanation() == null ? Map.of() : OM.readValue(p.getExplanation(), Map.class);
						Map<String, Object> one = new LinkedHashMap<>();
						one.put("studyProblemId", pid);
						one.put("no", p.getProblemNo());
						one.put("myChoice", choice);
						one.put("status", status);
						one.put("isCorrect", ok);
						one.put("hintLevel", hint);
						one.put("mistake", mistakeOf(ex, choice));       // 정답 번호는 보내지 않는다(해설 보기에서)
						items.add(one);
					}
					// 다시 풀어 맞힌 문제는 이미 넣은 오답노트를 해결로 바꾼다 (아직 안 넣었으면 학습 마치기 때 해결로 들어간다)
					List<Long> fixed = new ArrayList<>();
					for (Map<String, Object> it : items) if (Boolean.TRUE.equals(it.get("isCorrect"))) fixed.add((Long) it.get("studyProblemId"));
					if (!fixed.isEmpty()) {
						for (WrongNote w : em.createQuery(
								"select w from WrongNote w where w.status = 'ACTIVE' and w.studyAnswer.studyProblem.studyProblemId in :ids", WrongNote.class)
								.setParameter("ids", fixed)
								.getResultList()) w.setStatus("RESOLVED");
					}
					Map<String, Object> o = new LinkedHashMap<>();
					o.put("studyId", studyId);
					o.put("retryNo", retryNo);
					o.put("total", items.size());
					o.put("correct", correct);
					o.put("remaining", items.size() - correct);          // 아직 못 맞힌 문제 수 → 0이 아니면 또 다시 풀 수 있다
					o.put("items", items);
					System.out.println("[retry] study " + studyId + " " + retryNo + "회차 " + correct + "/" + items.size());
					return o;
				} catch (RuntimeException e) {
					throw e;
				} catch (Exception e) {
					throw new IllegalStateException(e);
				}
			});
		} finally {
			SUBMITTING.remove(studyId);
		}
	}

	@Override
	public Map<String, Object> askProblem(Long memberId, Long studyId, Long studyProblemId, String question, Integer pick, boolean reveal, Object history) throws Exception {
		long t0 = System.currentTimeMillis();
		String q = question == null ? "" : question.trim();
		if (q.isEmpty() || q.length() > 200) throw new IllegalArgumentException("질문은 1~200자로 써 주세요");
		TransactionTemplate tx = new TransactionTemplate(transactionManager);
		tx.setReadOnly(true);
		Map<String, Object> py = tx.execute(s -> {
			try {
				Study study = suggestStudyOf(memberId, studyId);
				StudyProblem p = studyProblemRepository.findById(studyProblemId)
						.filter(x -> x.getStudy().getStudyId().equals(studyId))
						.orElseThrow(() -> new IllegalArgumentException("이 할 일의 문제가 아닙니다: " + studyProblemId));
				Map<String, Object> card = OM.readValue(freshSuggest(study).getConcept(), Map.class);
				Map<String, Object> brief = new LinkedHashMap<>();
				for (String k : List.of("title", "lead", "body", "steps", "traps")) brief.put(k, card.get(k));
				Map<String, Object> ex = p.getExplanation() == null ? Map.of() : OM.readValue(p.getExplanation(), Map.class);
				// 정답 공개는 처음 풀기를 낸 뒤(해설 화면)에만 한다
				if (reveal && studyAttemptRepository.findFirstByStudy_StudyIdAndAttemptTypeAndSubmittedAtIsNotNullOrderByAttemptNoDesc(studyId, ATTEMPT_FIRST).isEmpty())
					throw new IllegalArgumentException("아직 제출하지 않은 문제입니다: " + studyId);
				Map<String, Object> prob = new LinkedHashMap<>();             // 정답 공개가 아니면 정답·해설은 넣지 않는다
				prob.put("passage", p.getPassage());
				prob.put("q", p.getStem());
				prob.put("sub", ex.get("sub"));
				prob.put("opts", OM.readValue(p.getChoices(), List.class));
				if (reveal) {
					prob.put("ans", p.getCorrectChoice());
					prob.put("why", ex.get("why"));
					prob.put("wn", ex.get("wn"));
				}
				Member m = study.getPlan().getMember();
				Map<String, Object> body = new HashMap<>();
				body.put("grade", PlanMakeServiceImpl.gradeText(m.getSchoolLevel(), m.getGrade()));
				body.put("scope", reveal ? "WRONG" : "PROBLEM");
				body.put("revealAnswer", reveal);
				body.put("conceptBrief", brief);
				body.put("problem", prob);
				body.put("studentPick", pick);
				body.put("question", q);
				body.put("history", PlanMakeServiceImpl.askHistory(history));
				return body;
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		});
		Map<String, Object> res = pythonClient.post(PlanAiFeature.STUDY, "/studyAsk", py);
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("kind", res.get("kind"));
		out.put("answer", res.get("answer"));
		out.put("fallback", res.get("fallback"));
		System.out.println("[problem-ask] study " + studyId + " problem " + studyProblemId + " " + res.get("kind") + " "
				+ (System.currentTimeMillis() - t0) + "ms");
		return out;
	}

	// ───────── 해설 ─────────

	@Override
	public Map<String, Object> getReview(Long memberId, Long studyId) throws Exception {
		TransactionTemplate tx = new TransactionTemplate(transactionManager);
		tx.setReadOnly(true);
		return tx.execute(s -> {
			try {
				Study study = suggestStudyOf(memberId, studyId);
				Map<String, Object> o = head(study);
				// 문제마다 처음 답(FIRST)과 마지막 답, 다시 푼 횟수
				Map<Long, StudyAnswer> first = new HashMap<>();
				Map<Long, StudyAnswer> last = new HashMap<>();
				Map<Long, Integer> retries = new HashMap<>();
				for (StudyAnswer a : studyAnswerRepository.findByAttempt_Study_StudyIdAndAttempt_SubmittedAtIsNotNullOrderByAttempt_AttemptId(studyId)) {
					Long pid = a.getStudyProblem().getStudyProblemId();
					if (ATTEMPT_FIRST.equals(a.getAttempt().getAttemptType())) first.put(pid, a);
					else retries.merge(pid, 1, Integer::sum);
					last.put(pid, a);
				}
				o.put("submitted", !first.isEmpty());
				if (first.isEmpty()) return o;
				List<Map<String, Object>> items = new ArrayList<>();
				for (StudyProblem p : studyProblemRepository.findByStudy_StudyIdAndOriginOrderByProblemNo(studyId, ORIGIN_EXAMPLE)) {
					Long pid = p.getStudyProblemId();
					Map<String, Object> ex = p.getExplanation() == null ? Map.of() : OM.readValue(p.getExplanation(), Map.class);
					StudyAnswer f = first.get(pid);
					StudyAnswer l = last.get(pid);
					Map<String, Object> one = new LinkedHashMap<>();
					one.put("studyProblemId", pid);
					one.put("no", p.getProblemNo());
					one.put("passage", p.getPassage());
					one.put("q", p.getStem());
					one.put("sub", ex.get("sub"));
					one.put("opts", OM.readValue(p.getChoices(), List.class));
					one.put("correctChoice", p.getCorrectChoice());       // 화면이 [해설 보기]를 누른 뒤에 보여 준다
					one.put("solve", ex.get("solve"));
					one.put("why", ex.get("why"));
					one.put("wn", ex.get("wn"));
					one.put("tip", p.getTip());
					one.put("firstChoice", f == null ? null : f.getChoice());
					one.put("firstStatus", f == null ? "UNANSWERED" : f.getAnswerStatus());
					one.put("firstMistake", f == null ? null : mistakeOf(ex, f.getChoice()));
					one.put("retryCount", retries.getOrDefault(pid, 0));
					one.put("lastChoice", l == null ? null : l.getChoice());
					one.put("lastStatus", l == null ? "UNANSWERED" : l.getAnswerStatus());
					one.put("lastMistake", l == null ? null : mistakeOf(ex, l.getChoice()));
					one.put("inWrongNote", l != null && Boolean.TRUE.equals(l.getInWrongNote()));
					items.add(one);
				}
				o.put("items", items);
				return o;
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		});
	}

	// ───────── 오답노트 넣기 (학습 마치기) ─────────
	// wrong_note 칸은 팀원 형식에 맞춘다: question_snapshot 키, 보기 번호 1부터의 글자, reason_type은 화면이 아는 값.
	// grading_result_id는 비워 두고 study_answer_id(처음 풀기 답)로 잇는다
	private static final Map<Long, Object> WRONG_NOTE_LOCKS = new ConcurrentHashMap<>();

	@Override
	public Map<String, Object> saveWrongNotes(Long memberId, Long studyId) throws Exception {
		// 같은 할 일을 동시에 두 번 넣지 않게 (화면이 두 번 부르는 경우: StrictMode, 새로고침, 탭 두 개)
		Object lock = WRONG_NOTE_LOCKS.computeIfAbsent(studyId, k -> new Object());
		synchronized (lock) {
			TransactionTemplate tx = new TransactionTemplate(transactionManager);
			return tx.execute(s -> {
				try {
					return saveWrongNotesTx(memberId, studyId);
				} catch (RuntimeException e) {
					throw e;
				} catch (Exception e) {
					throw new IllegalStateException(e);
				}
			});
		}
	}

	private Map<String, Object> saveWrongNotesTx(Long memberId, Long studyId) throws Exception {
		Study study = suggestStudyOf(memberId, studyId);
		// 문제마다 처음 답(FIRST, 마지막으로 낸 것)과 마지막 답, 다시 푼 횟수 (getReview와 같은 기준)
		Map<Long, StudyAnswer> first = new HashMap<>();
		Map<Long, StudyAnswer> last = new HashMap<>();
		Map<Long, Integer> retries = new HashMap<>();
		for (StudyAnswer a : studyAnswerRepository.findByAttempt_Study_StudyIdAndAttempt_SubmittedAtIsNotNullOrderByAttempt_AttemptId(studyId)) {
			Long pid = a.getStudyProblem().getStudyProblemId();
			if (ATTEMPT_FIRST.equals(a.getAttempt().getAttemptType())) first.put(pid, a);
			else retries.merge(pid, 1, Integer::sum);
			last.put(pid, a);
		}
		Map<String, Object> out = new LinkedHashMap<>();
		if (first.isEmpty()) {           // 아직 예제를 내지 않았다
			out.put("saved", 0);
			out.put("updated", 0);
			return out;
		}
		// 이 할 일에서 이미 넣은 오답노트 (문제 번호 → 노트)
		List<WrongNote> existing = em.createQuery(
				"select w from WrongNote w where w.studyAnswer.attempt.study.studyId = :sid", WrongNote.class)
				.setParameter("sid", studyId)
				.getResultList();
		Map<Long, WrongNote> byProblem = new HashMap<>();
		for (WrongNote w : existing) byProblem.put(w.getStudyAnswer().getStudyProblem().getStudyProblemId(), w);

		Member member = study.getPlan().getMember();
		int saved = 0;
		int updated = 0;
		for (StudyProblem p : studyProblemRepository.findByStudy_StudyIdAndOriginOrderByProblemNo(studyId, ORIGIN_EXAMPLE)) {
			Long pid = p.getStudyProblemId();
			StudyAnswer f = first.get(pid);
			if (f == null || "CORRECT".equals(f.getAnswerStatus())) continue;   // 처음에 맞힌 문제는 넣지 않는다
			StudyAnswer l = last.get(pid);
			String status = l != null && "CORRECT".equals(l.getAnswerStatus()) ? "RESOLVED" : "ACTIVE";

			WrongNote old = byProblem.get(pid);
			if (old != null) {
				// 이미 넣었으면 플랜에서 다시 풀어 맞힌 문제만 해결로 올린다.
				// 해결을 미해결로 내리거나 retry_count를 바꾸지 않는다 (오답노트에서 다시 푼 결과를 덮어쓰지 않게)
				if ("RESOLVED".equals(status) && "ACTIVE".equals(old.getStatus())) {
					old.setStatus("RESOLVED");
					updated++;
				}
				continue;
			}

			Map<String, Object> ex = p.getExplanation() == null ? new HashMap<>() : OM.readValue(p.getExplanation(), Map.class);
			String why = textOf(ex.get("why"));
			String wn = textOf(ex.get("wn"));
			String mistake = mistakeOf(ex, f.getChoice());
			String reasonType = "WRONG".equals(f.getAnswerStatus()) ? "CONCEPT_ERROR" : "BLANK";   // 모르겠어요·안 풂은 BLANK
			String analysis;
			if ("UNKNOWN".equals(f.getAnswerStatus())) analysis = joinText("모르겠어요를 골랐어요.", wn);
			else if ("UNANSWERED".equals(f.getAnswerStatus())) analysis = joinText("풀지 않은 문제예요.", wn);
			else if (mistake != null) analysis = joinText("고른 답은 '" + mistake + "'에서 나오는 답이에요.", wn);
			else analysis = wn == null ? "개념을 다시 확인해 보세요." : wn;
			String originalAnswer = "WRONG".equals(f.getAnswerStatus()) && f.getChoice() != null ? String.valueOf(f.getChoice() + 1) : null;

			// 문제 스냅샷: 팀원 형식(snapshotVersion 1)의 키 그대로. questionNo는 글자, choices는 {no, text}만
			List<?> opts = OM.readValue(p.getChoices(), List.class);
			List<Map<String, Object>> choices = new ArrayList<>();
			for (int i = 0; i < opts.size(); i++) {
				Map<String, Object> c = new LinkedHashMap<>();
				c.put("no", i + 1);
				c.put("text", underlineToBracket(String.valueOf(opts.get(i))));
				choices.add(c);
			}
			String sub = textOf(ex.get("sub"));
			String questionText = sub == null ? p.getStem() : p.getStem() + "\n\n<보기>\n" + underlineToBracket(sub);
			Map<String, Object> meta = new LinkedHashMap<>();
			meta.put("reasonType", reasonType);
			meta.put("errorAnalysis", analysis);
			meta.put("failureReason", null);
			Map<String, Object> snap = new LinkedHashMap<>();
			snap.put("snapshotVersion", 1);
			snap.put("questionId", null);
			snap.put("questionNo", String.valueOf(p.getProblemNo()));
			snap.put("questionType", "MULTIPLE_CHOICE");
			snap.put("questionText", questionText);
			snap.put("passage", underlineToBracket(p.getPassage()));
			snap.put("commonPassage", null);
			snap.put("choices", choices);
			snap.put("studentAnswer", originalAnswer);
			snap.put("studentSolution", null);
			snap.put("answerStatus", f.getAnswerStatus());
			snap.put("unitName", p.getUnitName());
			snap.put("reviewed", true);
			snap.put("gradingMetadata", meta);
			snap.put("source", "PLAN_STUDY");             // 우리 쪽 정보 (팀원 코드는 읽지 않는 키)
			snap.put("studyId", studyId);
			snap.put("studyProblemId", pid);
			snap.put("planType", study.getPlan().getPlanType());

			em.persist(WrongNote.builder()
					.member(member)
					.studyAnswer(f)
					.gradingResult(null)
					.levelTestAnswer(null)
					.unitName(p.getUnitName())
					.subjectCode(study.getSubjectPlan().getSubjectCode())
					.questionSnapshot(OM.writeValueAsString(snap))
					.originalAnswer(originalAnswer)
					.correctAnswer(String.valueOf(p.getCorrectChoice() + 1))
					.explanation(joinText(why, wn))
					.reasonType(reasonType)
					.errorAnalysis(analysis)
					.retryCount(0)                // 오답노트에서 다시 푼 횟수. 플랜 다시 풀기 횟수는 study_attempt에 있다
					.status(status)
					.build());
			saved++;
		}
		out.put("saved", saved);
		out.put("updated", updated);
		System.out.println("[wrong-note] study " + studyId + " saved " + saved + " updated " + updated);
		return out;
	}

	// 지문의 밑줄 표시 [[ ]]는 오답노트 화면(글자 그대로 보여 줌)에서 「 」로 보이게 바꾼다
	private static String underlineToBracket(String s) {
		return s == null ? null : s.replace("[[", "「").replace("]]", "」");
	}

	private static String textOf(Object o) {
		if (o == null) return null;
		String t = String.valueOf(o).trim();
		return t.isEmpty() ? null : t;
	}

	private static String joinText(String a, String b) {
		if (a == null) return b;
		if (b == null) return a;
		return a + " " + b;
	}

	@Override
	@Transactional
	public void changeStudyDay(Long memberId, Long studyId, LocalDate day) throws Exception {
		Study study = studyRepository.findById(studyId).orElseThrow(()->new Exception("할 일 조회 오류(날짜 수정 중)"));
		if(!study.getPlan().getMember().getMemberId().equals(memberId)) {
			throw new Exception("할 일 수정중 본인 할 일 아님");
		}
		if(!study.getPlan().getStatus().equals("ACTIVE")) {
			throw new Exception("할 일 수정중 진행중인 플랜의 할 일이 아님");
		}
		if(!study.getIsActive()) {
			throw new Exception("할 일 수정중 비할성화 된 할 일");
		}
		if(study.getChecked()) {
			throw new Exception("할 일 수정중 이미 체크 된 할 일");
		} 
		if (day.isBefore(LocalDate.now())) {
		    throw new Exception("지난 날짜로는 옮길 수 없어요");
		}
		if (day.isBefore(study.getPlan().getStartDate()) || day.isAfter(study.getPlan().getEndDate())) {
		    throw new Exception("플랜 기간 안의 날짜만 고를 수 있어요");
		}
		study.setStudyDate(day);
	}

	@Override
	@Transactional
	public void deleteStudy(Long memberId, Long studyId) throws Exception {
		Study study = studyRepository.findById(studyId).orElseThrow(()->new Exception("할 일 조회 오류(플랜에서 제외)"));
		if(!study.getPlan().getMember().getMemberId().equals(memberId)) {
			throw new Exception("할 일 제거중 본인 할 일 아님");
		}
		if(!study.getPlan().getStatus().equals("ACTIVE")) {
			throw new Exception("할 일 제거중 진행중인 플랜의 할 일이 아님");
		}
		if(!study.getIsActive()) {
			throw new Exception("할 일 제거중 비할성화 된 할 일");
		}
		study.setIsActive(false);

		// AI 제안으로 넣은 할 일이면, 남은 할 일이 없을 때 제안 칸으로 되돌린다 (수정하기에서 다시 넣을 수 있게)
		PlanSuggestion ps = study.getSourceSuggest();
		if (ps != null && !studyRepository.existsBySourceSuggest_SuggestIdAndIsActiveTrue(ps.getSuggestId())) {
			ps.setStatus("OFFERED");
			ps.setStartDate(null);
			ps.setEndDate(null);
		}
	}
}
