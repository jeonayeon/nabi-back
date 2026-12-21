package com.nabi.service.consult;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.AdmissionResult;
import com.nabi.entity.Consult;
import com.nabi.entity.ConsultMessage;
import com.nabi.entity.ConsultSummary;
import com.nabi.entity.Goal;
import com.nabi.entity.Member;
import com.nabi.entity.MockScore;
import com.nabi.entity.MockScoreArea;
import com.nabi.entity.Roadmap;
import com.nabi.entity.SchoolScore;
import com.nabi.repository.AdmissionResultRepository;
import com.nabi.repository.ConsultMessageRepository;
import com.nabi.repository.ConsultRepository;
import com.nabi.repository.ConsultSummaryRepository;
import com.nabi.repository.GoalRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.MockScoreAreaRepository;
import com.nabi.repository.MockScoreRepository;
import com.nabi.repository.RoadmapRepository;
import com.nabi.repository.SchoolScoreRepository;
import com.nabi.service.aiLog.AiLogService;

/**
 * 입시 로드맵 (수시 · 정시)
 * - 수시: 목표 = 학교마다 필요한 내신 등급 (작을수록 좋음), 그래프 = 학기별 내신
 * - 정시: 목표 = 학교마다 필요한 백분위 (클수록 좋음), 그래프 = 모의고사별 평균 백분위
 * - 학기별 할 일은 파이썬(LLM)이 로드맵 만들 때 한 번만 만들고 고정 (content.semesters)
 *   기준은 특정 학교가 아니라 희망 학과 · 전형 종류 (content.planFocus) - 학교를 눌러도 할 일은 같고, 숫자 목표만 화면이 학교마다 계산
 *   (roadmapPlan은 예전 화면용으로 남겨 둠 - 지금 화면은 안 부름)
 */
@Service
@Transactional
public class RoadmapServiceImpl implements RoadmapService {

	@Autowired
	private ConsultCreditService consultCreditService; // [입시 크레딧] 추가

	@Autowired
	private ConsultMessageRepository consultMessageRepository;
	@Autowired
	private AdmissionResultRepository admissionResultRepository;
	@Autowired
	private RoadmapRepository roadmapRepository;
	@Autowired
	private ConsultRepository consultRepository;
	@Autowired
	private ConsultSummaryRepository consultSummaryRepository;
	@Autowired
	private SchoolScoreRepository schoolScoreRepository;
	@Autowired
	private MockScoreRepository mockScoreRepository;
	@Autowired
	private MockScoreAreaRepository mockScoreAreaRepository;
	@Autowired
	private MemberRepository memberRepository;
	@Autowired
	private GoalRepository goalRepository;
	@Autowired
	private ObjectMapper objectMapper;
	@Autowired
	private AiLogService aiLogService; // LLM 부르고 ai_call_log 기록
	@Value("${gradeAiURL}")
	private String gradeAiURL; // 파이썬 서버 주소 (application.properties)	
	
	// 학기 순서 - 그래프 · 남은 학기 계산에 씀
	private static final String[] SEMESTERS = {"1-1", "1-2", "2-1", "2-2", "3-1", "3-2"};
	// 합격 통계를 목표 내신으로 쓰는 최소 합격자 수 (통계 화면 MIN_SAMPLE과 같게)
	private static final int TARGET_MIN = 5;
	
	
	// 새로 만들기 팝업 - 이 종류(수시/정시) 상담 목록 + 요약이 있는지(ready)
	@Override
	public List<Map<String, Object>> pickList(Long memberId, String type) throws Exception {
		List<Map<String, Object>> list = new ArrayList<>();
		for(Consult c : consultRepository.findByMember_MemberIdAndTypeOrderByCreatedAtDesc(memberId, type) ) {
			Optional<ConsultSummary> s = consultSummaryRepository.findById(c.getConsultId());
			// 상담을 끝내서 요약(대학별 판정)이 있어야 로드맵 재료로 쓸 수 있음
			boolean ready = s.isPresent() && s.get().getUnivVerdict() != null;
			
			Map<String, Object> one = new HashMap<>();
			one.put("consultId", c.getConsultId());
			one.put("title", c.getTitle());
			one.put("createdAt", c.getCreatedAt());
			one.put("ready", ready); // 화면은 ready true만 보여줌
			one.put("univCnt", ready ? objectMapper.readValue(s.get().getUnivVerdict(), List.class).size() : 0);
			list.add(one);
		}
		return list;
	}

	// 버전 목록 - 버전 선택 드롭다운 (최신부터)
	@Override
	public List<Map<String, Object>> versionList(Long memberId, String type) throws Exception {
		List<Map<String, Object>> list = new ArrayList<>();
		for(Roadmap r : roadmapRepository.findByMember_MemberIdAndTypeOrderByCreatedAtDesc(memberId, type)) {
			Map<String, Object> one = new HashMap<>();
			one.put("roadmapId", r.getRoadmapId());
			one.put("createdAt", r.getCreatedAt());
			one.put("isCurrent", r.getIsCurrent());
			list.add(one);
		}
		return list;
	}

	// 로드맵 하나 - 저장된 내용 + 만든 상담 + 실제 성적(수시 내신 / 정시 모의고사) + 지금 학기
	@Override
	public Map<String, Object> roadmapDetail(Long memberId, String type, Long roadmapId) throws Exception {
		Map<String, Object> result = new HashMap<>();
		
		// 1. 고른 버전, 없으면 지금 버전(isCurrent)
		Roadmap roadmap = null;
		if(roadmapId != null) {
			roadmap = roadmapRepository.findById(roadmapId)
					.orElseThrow(() -> new Exception("로드맵 없음"));
			// 남의 로드맵 · 다른 종류 로드맵은 못 봄
			if(!memberId.equals(roadmap.getMember().getMemberId())
					|| !type.equals(roadmap.getType())) {
				throw new Exception("내 로드맵만 볼 수 있음");
			}
		} else {
			for(Roadmap r : roadmapRepository.findByMember_MemberIdAndTypeOrderByCreatedAtDesc(memberId, type)) {
				if(Boolean.TRUE.equals(r.getIsCurrent())) {
					roadmap = r; break;
				}
			}
		}
			
		// 2. 실제 성적 · 지금 학기는 로드맵이 없어도 보냄 (빈 화면에서도 씀)
		// actual: 학기별 내신 {"1-1": 2.6 ...} - 수시 그래프
		// mocks: 모의고사별 평균 백분위 [{name, date, kind, pct}] 오래된 순 - 정시 그래프
		result.put("actual", semesterMap(schoolScoreRepository.findByMember_MemberIdIn(Collections.singletonList(memberId))));
		result.put("mocks", "JEONGSI".equals(type) ? mockList(memberId) : new ArrayList<>());
		result.put("nowSem", nowSem(memberId));
		
		if(roadmap == null) {
			result.put("roadmap", null); // 아직 안 만든 경우 → 화면은 빈 화면
			return result;
		}
		
		// 3. 저장된 내용 JSON 글자 → Map
		Map<String, Object> one = new HashMap<>();
		one.put("roadmapId", roadmap.getRoadmapId());
		one.put("createdAt", roadmap.getCreatedAt());
		one.put("isCurrent", roadmap.getIsCurrent());
		one.put("content", objectMapper.readValue(roadmap.getContent(), Map.class));
		
		// 4. 만든 상담 - 저장은 번호만 해 둬서 제목 · 날짜를 붙여서 보냄
		List<Map<String, Object>> consults = new ArrayList<>();
		for(Object id : objectMapper.readValue(roadmap.getConsultIds(), List.class)) {
			Optional<Consult> c = consultRepository.findById(Long.valueOf(id.toString()));
			if(!c.isPresent()) continue; // 지워진 상담은 건너뜀
			Map<String, Object> cm = new HashMap<>();
			cm.put("consultId", c.get().getConsultId());
			cm.put("title", c.get().getTitle());
			cm.put("createdAt", c.get().getCreatedAt());
			consults.add(cm);
		}
		one.put("consults", consults);
		result.put("roadmap", one);
		return result;
	}
		
	// 학기 성적 목록 → { "1-1": 2.6, "1-2": 2.3 ... } (학기 순서대로)
	private Map<String, Double> semesterMap(List<SchoolScore> list) {
		Map<String, Double> map = new LinkedHashMap<>();
		for(String sem : SEMESTERS) {
			for(SchoolScore s : list) {
				if(s.getAvgGrade() == null) continue;
				if(sem.equals(s.getSchoolGrade() + "-" + s.getSemester())) map.put(sem, s.getAvgGrade().doubleValue());
			}
		}
		return map;
	}
	
	// 모의고사 목록 → [{mockId, name, date, kind, pct}] 오래된 순
	// pct = 그 시험 영역들의 백분위 평균 (백분위가 없는 영역 - 영어 · 한국사 같은 절대평가는 빼고 계산)
	private List<Map<String, Object>> mockList(Long memberId) {
		List<Map<String, Object>> list = new ArrayList<>();
		// 저장소가 최신 → 오래된 순으로 줌
		for(MockScore m : mockScoreRepository.findByMember_MemberIdOrderByExamDateDesc(memberId)) {
			int sum = 0;
			int cnt = 0;
			for(MockScoreArea a : mockScoreAreaRepository.findByMock_MockId(m.getMockId())) {
				if(a.getPercentile() == null) continue;
				sum += a.getPercentile();
				cnt++;
			}
			if(cnt == 0) continue; // 백분위가 하나도 없는 시험은 그래프에 못 찍음
			
			Map<String, Object> one = new HashMap<>();
			one.put("mockId", m.getMockId());
			one.put("name", m.getExamName());
			one.put("date", m.getExamDate() == null ? null : m.getExamDate().toString()); // "2026-09-03"
			one.put("kind", m.getExamKind()); // MOCK / SUNEUNG
			one.put("pct", round1(sum / (double) cnt));
			list.add(one);
		}
		Collections.reverse(list); // 그래프는 왼쪽(옛날) → 오른쪽(최근)이라 뒤집음
		return list;
	}
	
	// 지금 학기 - 회원 학년 + 달 (3~8월 1학기, 9~2월 2학기)
	// 회원 학년이 진급 반영 안 돼 있을 수 있어서, 등록한 내신의 마지막 학기보다 앞이면 그 학기를 씀
	private String nowSem(Long memberId) throws Exception {
		Member member = memberRepository.findById(memberId).orElseThrow(() -> new Exception("회원 없음"));
		
		// 1. 회원 학년 + 달
		String byGrade = null;
		if(member.getGrade() != null) {
			int month = LocalDate.now().getMonthValue();
			int semester = (month >= 3 && month <= 8) ? 1 : 2;
			byGrade = member.getGrade() + "-" + semester;
		}
		
		// 2. 등록한 내신의 마지막 학기 (semesterMap은 학기 순서대로라 마지막 키가 가장 늦은 학기)
		String byScore = null;
		for(String sem : semesterMap(schoolScoreRepository.findByMember_MemberIdIn(Collections.singletonList(memberId))).keySet()) {
			byScore = sem;
		}
		
		// 3. 둘 중 더 늦은 학기
		if(byGrade == null) return byScore;
		if(byScore == null) return byGrade;
		List<String> order = Arrays.asList(SEMESTERS);
		return order.indexOf(byScore) > order.indexOf(byGrade) ? byScore : byGrade;
	}

	// 로드맵 만들기
	@Override
	public Map<String, Object> makeRoadmap(Long memberId, String type, List<Long> consultIds) throws Exception {
		if(consultIds == null || consultIds.isEmpty()) throw new Exception("상담을 골라 주세요");
		// 상담 하나당 로드맵 하나 - 여러 상담을 섞어서 만들지 않음 (화면도 하나만 고르게 바뀜)
		if(consultIds.size() > 1) throw new Exception("상담은 하나만 고를 수 있어요");
		
		// 1. 고른 상담 확인 - 내 상담 + 같은 종류(수시/정시)만
		List<Consult> consults = new ArrayList<>();
		for(Long id : consultIds) {
			Consult c = consultRepository.findByConsultIdAndMember_MemberId(id, memberId)
					.orElseThrow(() -> new Exception("상담 없음"));
			if(!type.equals(c.getType())) throw new Exception("수시 · 정시가 다른 상담이 섞여 있어요");
			consults.add(c);
		}
		consults.sort((a,b) -> b.getCreatedAt().compareTo(a.getCreatedAt())); // 최신 상담이 앞
		
		// 2. 요약 · 판정 학교 모으기
		List<Map<String, Object>> summaries = new ArrayList<>();
		List<Map<String, Object>> targets = new ArrayList<>();
		for(Consult c : consults) {
			ConsultSummary s = consultSummaryRepository.findById(c.getConsultId())
					.orElseThrow(() -> new Exception("요약 없음"));
			if(s.getUnivVerdict() == null)
				throw new Exception("요약이 없는 상담이에요: " + c.getTitle());
			
			summaries.add(summaryOf(c, s));
			
			// 판정 학교 - 고른 상담의 학교를 그대로 다 넣음 (같은 학교가 겹쳐도 막지 않음)
			for(Object o : objectMapper.readValue(s.getUnivVerdict(), List.class)) {
				targets.add(new HashMap<>((Map<String, Object>) o));
			}
		}
		
		// 2-1. [목표 학교 표시] 수정: 원래는 마이페이지 목표 학교만 남기고, 하나도 안 겹치면 오류로 막았음
		//      → 상담 학교는 전부 넣고, 목표와 같은 학교 · 학과에 isGoal = true 표시 + 목록 맨 앞으로
		//      (목표를 안 정했거나 하나도 안 겹쳐도 막지 않음, 목표 학교 안에서는 상담 순서 그대로)
		List<Map<String, String>> goals = goalUnivs(memberId);
		List<Map<String, Object>> goalFirst = new ArrayList<>(); // 목표 학교
		List<Map<String, Object>> others = new ArrayList<>();    // 나머지 상담 학교
		for(Map<String, Object> t : targets) {
			boolean isGoal = false;
			for(Map<String, String> g : goals) {
				if(same(g.get("univ"), t.get("univ")) && same(g.get("major"), t.get("major"))) {
					isGoal = true;
					break;
				}
			}
			t.put("isGoal", isGoal);
			(isGoal ? goalFirst : others).add(t);
		}
		targets = new ArrayList<>(goalFirst);
		targets.addAll(others);
		
		// 3. 학교마다 목표 점수
		if("SUSI".equals(type)) {
			// 수시: 목표 내신 ① 우리 합격 통계 중간값 → ② 상담 표 추정 → ③ 없음
			List<AdmissionResult> results = admissionResultRepository
					.findByVerificationStatusAndAdmPeriodAndMember_StatsAgreeTrue("APPROVED", "SUSI");
			for(Map<String, Object> t : targets) {
				// 3-1. 우리 합격 통계 - 같은 학교 · 학과 · 전형 합격자가 5명 이상일 때만
				String admType = admTypeOf(String.valueOf(t.get("method")));
				List<Double> grades = new ArrayList<>();
				for(AdmissionResult r : results) {
					if(!"PASS".equals(r.getResult()) || r.getSusiGrade() == null) continue;
					if(!same(r.getUnivName(), t.get("univ")) || !same(r.getMajorName(), t.get("major"))) continue;
					if(admType != null && !admType.equals(r.getAdmType())) continue;
					grades.add(r.getSusiGrade().doubleValue());
				}
				if(grades.size() >= TARGET_MIN) {
					Collections.sort(grades);
					t.put("naesin", round2(median(grades)));
					t.put("naesinSrc", "STATS");
					t.put("naesinText", "합격자 " + grades.size() + "명 중간값");
					continue;
				}
				
				// 3-2. 상담 표에 나온 추정 내신 ("약 2.2등급(추정)", "1.8~2.2등급(추정)")
				String text = tableNaesin(consults, t);
				Double num = parseGrade(text);
				if(num != null) {
					t.put("naesin", num);
					t.put("naesinSrc", "CONSULT");
					t.put("naesinText", text);
				}
				// 3-3. 둘 다 없으면 naesin 없음 → 화면에 "내신 기준 정보 없음"
			}
		} else {
			// 정시: 목표 백분위 = 상담 정시 표의 컷(cutInfo)에서 숫자 뽑기
			// (합격 통계의 정시 성적은 등급이라 백분위와 단위가 달라서 안 씀)
			for(Map<String, Object> t : targets) {
				String text = tableCut(consults, t);
				Double pct = parsePct(text);
				if(pct != null) {
					t.put("pct", pct);
					t.put("pctSrc", "CONSULT");
					t.put("pctText", text);
				}
				// 없으면 pct 없음 → 화면에 "목표 점수 정보 없음"
			}
		}
		
		// 4. 기준 학교 - 목표 점수가 있는 첫 번째 학교, 없으면 -1
		//    [목표 학교 표시] 목표 학교가 목록 맨 앞에 있어서, 목표 학교 중 점수 있는 곳이 먼저 기준이 됨
		//    (목표 학교에 점수가 하나도 없으면 나머지 상담 학교 중 첫 번째)
		String goalKey = "SUSI".equals(type) ? "naesin" : "pct";
		int baseIdx = -1;
		for(int i = 0; i < targets.size(); i++) {
			if(targets.get(i).get(goalKey) != null) {
				baseIdx = i; break;
			}
		}
		
		// 5. 학기별 할 일 - 한 번만 만들고 고정 (어느 학교를 눌러도 같은 할 일, 숫자 목표는 화면이 학교마다 계산)
		//    기준은 특정 학교가 아니라 희망 학과 · 전형 종류 · 가장 도전적인 판정 · 최저 유무
		if(targets.isEmpty()) throw new Exception("고른 상담에 판정 학교가 없어요");
		Map<String, Object> focus = planFocus(targets);
		List<Object> plan = callPlan(memberId, type, targets, focus, summaries);
		
		// 6. 이전 지금 버전 → 기록으로 (먼저 반영해야 지금 버전 중복 오류 안 남)
		for(Roadmap r : roadmapRepository.findByMember_MemberIdAndTypeOrderByCreatedAtDesc(memberId, type)) {
			if(Boolean.TRUE.equals(r.getIsCurrent())) r.setIsCurrent(false);
		}
		roadmapRepository.flush();
		
		// 7. 새 버전 저장
		Map<String, Object> content = new HashMap<>();
		content.put("targets", targets);
		content.put("baseIdx", baseIdx);
		content.put("semesters", plan);     // 학기별 할 일 - 고정
		content.put("planFocus", focus);    // 할 일을 만든 기준 (학과 · 전형 종류) - 화면 제목 줄에 씀
		
		// 목록에 보일 대표 학교 글자 (DB 칸이 300자)
		Map<String, Object> base = targets.get(baseIdx >= 0 ? baseIdx : 0);
		String targetText = base.get("univ") + " " + base.get("major");
		if(targetText.length() > 300) targetText = targetText.substring(0, 300);
		
		Roadmap saved = roadmapRepository.save(Roadmap.builder()
				.member(memberRepository.findById(memberId).orElseThrow(()
						-> new Exception("회원 없음")))
				.type(type)
				.isCurrent(true)
				.targetText(targetText)
				.content(objectMapper.writeValueAsString(content))
				.consultIds(objectMapper.writeValueAsString(consultIds))
				.build());
		
		// 8. 화면용으로 바로 돌려줌 (화면이 다시 안 불러도 되게)
		return roadmapDetail(memberId, type, saved.getRoadmapId());
	}
	
	// 목표 학교를 눌렀을 때 - 저장된 할 일이 있으면 그대로, 없으면 만들어서 이 버전에 추가 저장
	@Override
	public List<Object> roadmapPlan(Long memberId, Long roadmapId, int idx) throws Exception {
		Roadmap roadmap = roadmapRepository.findById(roadmapId)
				.orElseThrow(() -> new Exception("로드맵 없음"));
		if(!memberId.equals(roadmap.getMember().getMemberId())) throw new Exception("내 로드맵만 볼 수 있음");

		Map<String, Object> content = objectMapper.readValue(roadmap.getContent(), Map.class);
		// 예전 버전엔 plans가 없음 → 빈 Map에서 시작
		Map<String, Object> plans = content.get("plans") == null
				? new HashMap<>() : (Map<String, Object>) content.get("plans");

		// 1. 이미 만든 학교면 저장된 것 (LLM 다시 안 부름)
		String key = String.valueOf(idx);
		if(plans.get(key) != null) return (List<Object>) plans.get(key);

		List<Map<String, Object>> targets = (List<Map<String, Object>>) content.get("targets");
		if(targets == null || idx < 0 || idx >= targets.size()) throw new Exception("없는 학교예요");

		// 2. 만든 상담 요약 다시 모으기 (지워진 상담 · 요약은 건너뜀)
		List<Map<String, Object>> summaries = new ArrayList<>();
		for(Object id : objectMapper.readValue(roadmap.getConsultIds(), List.class)) {
			Optional<Consult> c = consultRepository.findByConsultIdAndMember_MemberId(Long.valueOf(id.toString()), memberId);
			if(!c.isPresent()) continue;
			Optional<ConsultSummary> s = consultSummaryRepository.findById(c.get().getConsultId());
			if(!s.isPresent() || s.get().getUnivVerdict() == null) continue;
			summaries.add(summaryOf(c.get(), s.get()));
		}

		// 3. 이 학교 기준으로 만들고 이 버전에 추가 저장
		List<Object> plan = callPlan(memberId, roadmap.getType(), targets, targets.get(idx), summaries);
		plans.put(key, plan);
		content.put("plans", plans);
		roadmap.setContent(objectMapper.writeValueAsString(content)); // save 없이 트랜잭션 끝날 때 UPDATE
		return plan;
	}
	
	// 상담 요약 하나 → 파이썬에 보낼 Map (로드맵 만들기 · 학교별 할 일 같이 씀)
	// 요약 칸은 JSON 글자로 저장돼 있어서 읽어서 넣음
	private Map<String, Object> summaryOf(Consult c, ConsultSummary s) throws Exception {
		Map<String, Object> sm = new HashMap<>();
		sm.put("title", c.getTitle());
		sm.put("scoreAnalysis", s.getScoreAnalysis() == null ? ""
				: objectMapper.readValue(s.getScoreAnalysis(), String.class));
		sm.put("seteukDirection", s.getSeteukDirection() == null ? new ArrayList<>()
				: objectMapper.readValue(s.getSeteukDirection(), List.class));
		sm.put("effortDirection", s.getEffortDirection() == null ? new ArrayList<>()
				: objectMapper.readValue(s.getEffortDirection(), List.class));
		return sm;
	}
	
	// 학기별 할 일 - 지금 학기부터 3-2까지, 파이썬이 만듦
	// focusTarget: 할 일 기준 (로드맵 만들기는 planFocus의 학과 · 계열 기준, 예전 roadmapPlan은 학교 한 줄)
	private List<Object> callPlan(Long memberId, String type, List<Map<String, Object>> targets,
			Map<String, Object> focusTarget, List<Map<String, Object>> summaries) throws Exception {
		// 남은 학기 - 지금 학기부터 3-2까지 (학년이 없으면 전부)
		String now = nowSem(memberId);
		List<Map<String, Object>> sems = new ArrayList<>();
		boolean started = (now == null);
		for(String sem : SEMESTERS) {
			if(sem.equals(now)) started = true;
			if(!started) continue;
			Map<String, Object> one = new HashMap<>();
			one.put("sem", sem);
			one.put("label", sem.charAt(0) + "학년 " + sem.charAt(2) + "학기");
			// 1학기 뒤엔 여름방학, 2학기 뒤엔 겨울방학, 3학년 2학기는 원서 · 수능 시즌이라 없음
			one.put("vacation", "3-2".equals(sem) ? null : (sem.endsWith("-1") ? "여름방학" : "겨울방학"));
			sems.add(one);
		}

		Map<String, Object> pyBody = new HashMap<>();
		pyBody.put("type", type);
		pyBody.put("nowSem", now);
		pyBody.put("semesters", sems);
		pyBody.put("actual", semesterMap(schoolScoreRepository.findByMember_MemberIdIn(Collections.singletonList(memberId))));
		pyBody.put("mocks", "JEONGSI".equals(type) ? mockList(memberId) : new ArrayList<>());
		pyBody.put("targets", targets);
		pyBody.put("focusTarget", focusTarget); // 이 기준으로 할 일을 씀
		pyBody.put("summaries", summaries);
		
		// [입시 크레딧] 추가: 로드맵 금액 선차감 → 성공하면 확정, 실패하면 돌려줌
		String creditKey = consultCreditService.reserve(memberId, ConsultCreditService.ROADMAP, String.valueOf(memberId));
		Map<String, Object> py;
		try {
			py = aiLogService.post(memberId, "AI_ADMISSION",
					gradeAiURL + "/consult/roadmap", pyBody);
			if(py == null || py.get("error") != null || py.get("semesters") == null) {
				throw new Exception("로드맵 생성 실패 " + (py == null ? "응답 없음" : py.get("error")));
			}
		} catch(Exception e) {
			consultCreditService.refund(memberId, creditKey);
			throw e;
		}
		consultCreditService.complete(memberId, creditKey);
		return (List<Object>) py.get("semesters");
	}
	
	
	// 수시 - 상담 표에서 이 학교 · 학과의 내신 글자 찾기
	// 전형까지 같은 줄을 먼저 쓰고, 없으면 학교 · 학과만 같은 줄 / 오래된 상담부터 봐서 마지막에 찾은 게 최신
	private String tableNaesin(List<Consult> consults, Map<String, Object> t) throws Exception {
		String sameMethod = null; // 학교 · 학과 · 전형 다 같은 줄
		String sameUniv = null;   // 학교 · 학과만 같은 줄
		for(int i = consults.size() - 1; i >= 0; i--) {
			for(ConsultMessage m : consultMessageRepository
					.findByConsult_ConsultIdOrderByTurnNoAscMessageIdAsc(consults.get(i).getConsultId())) {
				if(m.getTableData() == null) continue;
				for(Object tb : objectMapper.readValue(m.getTableData(), List.class)) {
					Object rows = ((Map<String, Object>) tb).get("rows");
					if(!(rows instanceof List)) continue;
					for(Object ro : (List<?>) rows) {
						Map<String, Object> r = (Map<String, Object>) ro;
						if(!same(r.get("univ"), t.get("univ"))
								|| !same(r.get("major"), t.get("major")))
							continue;

						// 교과 표는 naesinCut, 종합 표는 naesinRange
						Object v = r.get("naesinCut") != null
								? r.get("naesinCut")
								: r.get("naesinRange");
						if(v == null || v.toString().isBlank()) continue;

						if(same(r.get("method"), t.get("method"))) sameMethod = v.toString();
						else sameUniv = v.toString();
					}
				}
			}
		}
		return sameMethod != null ? sameMethod : sameUniv;
	}
	
	// 정시 - 상담 정시 표에서 이 학교 · 학과의 컷 글자(cutInfo) 찾기
	// 오래된 상담부터 봐서 마지막에 찾은 게 최신
	private String tableCut(List<Consult> consults, Map<String, Object> t) throws Exception {
		String found = null;
		for(int i = consults.size() - 1; i >= 0; i--) {
			for(ConsultMessage m : consultMessageRepository
					.findByConsult_ConsultIdOrderByTurnNoAscMessageIdAsc(consults.get(i).getConsultId())) {
				if(m.getTableData() == null) continue;
				for(Object tb : objectMapper.readValue(m.getTableData(), List.class)) {
					Object rows = ((Map<String, Object>) tb).get("rows");
					if(!(rows instanceof List)) continue;
					for(Object ro : (List<?>) rows) {
						Map<String, Object> r = (Map<String, Object>) ro;
						if(!same(r.get("univ"), t.get("univ"))
								|| !same(r.get("major"), t.get("major")))
							continue;
						Object v = r.get("cutInfo");
						if(v == null || v.toString().isBlank()) continue;
						found = v.toString();
					}
				}
			}
		}
		return found;
	}
	
	// "약 2.2등급(추정)" → 2.2 / "1.8~2.2등급(추정)" → 2.0 (범위면 가운데) / 숫자 없으면 null
	private Double parseGrade(String text) {
		if(text == null) return null;
		List<Double> nums = new ArrayList<>();
		Matcher m = Pattern.compile("\\d+(\\.\\d+)?").matcher(text);
		while(m.find()) {
			double v = Double.parseDouble(m.group());
			if(v >= 1 && v <= 9) nums.add(v); // 등급 범위만
		}
		if(nums.isEmpty()) return null;
		if(nums.size() == 1) return nums.get(0);
		return round2((nums.get(0) + nums.get(1)) / 2);
	}
	
	// "백분위 92 (추정)" → 92 / "90~93" → 91.5 (범위면 가운데) / 백분위 범위(10~100) 숫자 없으면 null
	// 10 미만은 등급 · 군 숫자일 수 있어서 뺌
	private Double parsePct(String text) {
		if(text == null) return null;
		List<Double> nums = new ArrayList<>();
		Matcher m = Pattern.compile("\\d+(\\.\\d+)?").matcher(text);
		while(m.find()) {
			double v = Double.parseDouble(m.group());
			if(v >= 10 && v <= 100) nums.add(v);
		}
		if(nums.isEmpty()) return null;
		if(nums.size() >= 2 && text.contains("~")) return round1((nums.get(0) + nums.get(1)) / 2);
		return round1(nums.get(0));
	}
	
	// 할 일 기준 - 특정 학교가 아니라 희망 학과 · 계열
	// major: 가장 많이 나온 학과 / method: 고른 전형 종류 / verdict: 가장 도전적인 판정 / minRule: 확인된 최저 모음 (없으면 "없음")
	// univ는 "공통"으로 둬서 할 일에 특정 학교 이름이 안 들어가게
	private Map<String, Object> planFocus(List<Map<String, Object>> targets) {
		Map<String, Integer> majorCnt = new LinkedHashMap<>(); // 학과 → 나온 횟수 (나온 순서 유지)
		Set<String> tracks = new LinkedHashSet<>();            // 전형 종류 (학생부교과 · 학생부종합 · 논술)
		List<String> mins = new ArrayList<>();                 // 최저 기준 - 겹치는 건 한 번만
		for(Map<String, Object> t : targets) {
			majorCnt.merge(String.valueOf(t.get("major")), 1, Integer::sum);
			String adm = admTypeOf(String.valueOf(t.get("method")));
			if(adm != null) tracks.add(adm);
			String rule = t.get("minRule") == null ? "" : t.get("minRule").toString();
			if(!rule.isEmpty() && !"없음".equals(rule) && !rule.contains("확인 필요") && !mins.contains(rule)) mins.add(rule);
		}
		// 가장 많이 나온 학과 (같으면 먼저 나온 학과)
		String major = null;
		int max = 0;
		for(Map.Entry<String, Integer> e : majorCnt.entrySet()) {
			if(e.getValue() > max) { major = e.getKey(); max = e.getValue(); }
		}

		Map<String, Object> f = new HashMap<>();
		f.put("univ", "목표 학교 공통 (특정 학교 기준 아님)");
		f.put("major", major);
		f.put("majors", new ArrayList<>(majorCnt.keySet()));   // 목표 학과 전체
		f.put("method", String.join(" · ", tracks));
		f.put("verdict", targets.get(hardestIdx(targets)).get("verdict"));
		f.put("minRule", mins.isEmpty() ? "없음" : String.join(" / ", mins));
		return f;
	}
	
	// 가장 도전적인 판정의 학교 번호 (상향 > 적정 > 안정), 같으면 앞 학교
	// [판정 3단계] 소신 삭제 - 예전 상담에 남은 "소신"은 상향과 같은 순위로 봄
	private int hardestIdx(List<Map<String, Object>> targets) {
		List<String> order = Arrays.asList("안정", "적정", "상향", "소신");
		int idx = 0;
		for(int i = 1; i < targets.size(); i++) {
			if(Math.min(order.indexOf(String.valueOf(targets.get(i).get("verdict"))), 2)
					> Math.min(order.indexOf(String.valueOf(targets.get(idx).get("verdict"))), 2)) {
				idx = i;
			}
		}
		return idx;
	}
	
	// 판정 표의 전형 이름 → 합격 결과에 저장된 전형 글자
	private String admTypeOf(String method) {
		if(method.contains("교과")) return "학생부교과";
		if(method.contains("종합")) return "학생부종합";
		if(method.contains("논술")) return "논술";
		return null;
	}
	
	// 정렬된 목록의 중간값
	private double median(List<Double> sorted) {
		int n = sorted.size();
		return n % 2 == 1
				? sorted.get(n / 2)
				: (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2;
	}

	private double round1(double v) {
		return Math.round(v * 10) / 10.0;
	}
	
	private double round2(double v) {
		return Math.round(v * 100) / 100.0;
	}
	
	// 공백 빼고 같은 글자인지 ("건국대학교" = "건국 대학교")
	// 내 목표 학교 - goal.univ JSON: [{"univ":"건국대학교","major":"컴퓨터공학부"}, ...]
	private List<Map<String, String>> goalUnivs(Long memberId) throws Exception {
		Optional<Goal> goal = goalRepository.findById(memberId);
		if(!goal.isPresent() || goal.get().getUniv() == null) return new ArrayList<>();
		return objectMapper.readValue(goal.get().getUniv(), new TypeReference<List<Map<String, String>>>() {});
	}
	
	private boolean same(Object a, Object b) {
		if(a == null || b == null) return false;
		return a.toString().replace(" ", "").equals(b.toString().replace(" ", ""));
	}
}