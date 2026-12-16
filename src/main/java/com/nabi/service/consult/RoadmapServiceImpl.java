package com.nabi.service.consult;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.AdmissionResult;
import com.nabi.entity.Consult;
import com.nabi.entity.ConsultMessage;
import com.nabi.entity.ConsultSummary;
import com.nabi.entity.Member;
import com.nabi.entity.Roadmap;
import com.nabi.entity.SchoolScore;
import com.nabi.repository.AdmissionResultRepository;
import com.nabi.repository.ConsultMessageRepository;
import com.nabi.repository.ConsultRepository;
import com.nabi.repository.ConsultSummaryRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.RoadmapRepository;
import com.nabi.repository.SchoolScoreRepository;

@Service
@Transactional
public class RoadmapServiceImpl implements RoadmapService {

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
	private MemberRepository memberRepository;
	@Autowired
	private ObjectMapper objectMapper;
	
	// 그래프 학기 순서
	private static final String[] SEMESTERS = {"1-1", "1-2", "2-1", "2-2", "3-1", "3-2"};
	// 합격 통계를 목표 내신으로 쓰는 최소 합격자 수 (통계 화면 MIN_SAMPLE과 같게)
	private static final int TARGET_MIN = 5;
	
	
	// 새로 만들기 팝업
	@Override
	public List<Map<String, Object>> pickList(Long memberId, String type) throws Exception {
		List<Map<String, Object>> list = new ArrayList<>();
		for(Consult c : consultRepository.findByMember_MemberIdAndTypeOrderByCreatedAtDesc(memberId, type) ) {
			Optional<ConsultSummary> s = consultSummaryRepository.findById(c.getConsultId());
			boolean ready = s.isPresent() && s.get().getUnivVerdict() != null;
			
			Map<String, Object> one = new HashMap<>();
			one.put("consultId", c.getConsultId());
			one.put("title", c.getTitle());
			one.put("createdAt", c.getCreatedAt());
			one.put("ready", ready); // false면 화면에서 흐리게 + 체크 못함
			one.put("univCnt", ready ? objectMapper.readValue(s.get().getUnivVerdict(), List.class).size() : 0);
			list.add(one);
		}
		return list;
	}

	// 버전 목록 - 버전 선택 드롭다운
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

	// 로드맵 하나 - 저장된 내용 + 만든 상담 + 실제 학기 성적 + 지금 학기
	@Override
	public Map<String, Object> roadmapDetail(Long memberId, String type, Long roadmapId) throws Exception {
		Map<String, Object> result = new HashMap<>();
		
		// 1. 고른 버전, 없으면 지금
		Roadmap roadmap = null;
		if(roadmapId != null) {
			roadmap = roadmapRepository.findById(roadmapId)
					.orElseThrow(() -> new Exception("로드맵 없음"));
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
			
		// 2. 실제 학기 성적 · 지금 학기는 로드맵이 없어도 보냄 (빈 화면에서도 씀)
		result.put("actual", semesterMap(schoolScoreRepository.findByMember_MemberIdIn(Collections.singletonList(memberId))));
		result.put("nowSem", nowSem(memberId));
		
		if(roadmap == null) {
			result.put("roadmap", null); // 아직 안 만든 경우
			return result;
		}
		
		// 3. 저장된 내용 JSON 글자 → Map
		Map<String, Object> one = new HashMap<>();
		one.put("roadmapId", roadmap.getRoadmapId());
		one.put("createdAt", roadmap.getCreatedAt());
		one.put("isCurrent", roadmap.getIsCurrent());
		one.put("content", objectMapper.readValue(roadmap.getContent(), Map.class));
		
		// 4. 만든 상담, 번호 → 제목 · 날짜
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
	
	// 지금 학기 - 회원 학년 + 달 (3~8월 1학기, 9~2월 2학기)
	private String nowSem(Long memberId) throws Exception {
		Member member = memberRepository.findById(memberId).orElseThrow(() -> new Exception("회원 없음"));
		if(member.getGrade() == null) return null;
		int month = LocalDate.now().getMonthValue();
		int semester = (month >= 3 && month <= 8) ? 1 : 2;
		return member.getGrade() + "-" + semester;
	}

	// 로드맵 만들기
	@Override
	public Map<String, Object> makeRoadmap(Long memberId, String type, List<Long> consultIds) throws Exception {
		if(consultIds == null || consultIds.isEmpty()) throw new Exception("상담을 골라 주세요");
		
		// 1. 고른 상담 확인
		List<Consult> consults = new ArrayList<>();
		for(Long id : consultIds) {
			Consult c = consultRepository.findByConsultIdAndMember_MemberId(id, memberId)
					.orElseThrow(() -> new Exception("상담 없음"));
			if(!type.equals(c.getType())) throw new Exception("수시 · 정시가 다른 상담이 섞여 있어요");
			consults.add(c);
		}
		consults.sort((a,b) -> b.getCreatedAt().compareTo(a.getCreatedAt()));
		
		// 2. 요약, 판정학교 모으기
		List<Map<String, Object>> summaries = new ArrayList<>();
		List<Map<String, Object>> targets = new ArrayList<>();
		for(Consult c : consults) {
			ConsultSummary s = consultSummaryRepository.findById(c.getConsultId())
					.orElseThrow(() -> new Exception("요약 없음"));
			if(s.getUnivVerdict() == null)
				throw new Exception("요약이 없는 상담이에요: " + c.getTitle());
			
			Map<String, Object> sm = new HashMap<>();
			sm.put("title", c.getTitle());
			sm.put("scoreAnalysis", s.getScoreAnalysis() == null ? ""
					: objectMapper.readValue(s.getScoreAnalysis(), String.class));
			sm.put("seteukDirection", s.getSeteukDirection() == null ? new ArrayList<>()
					: objectMapper.readValue(s.getSeteukDirection(), List.class));
			sm.put("effortDirection", s.getEffortDirection() == null ? new ArrayList<>()
					: objectMapper.readValue(s.getEffortDirection(), List.class));
			summaries.add(sm);
			
			// 판정 학교 - 고른 상담의 학교를 그대로 다 넣음
			for(Object o : objectMapper.readValue(s.getUnivVerdict(), List.class)) {
				targets.add(new HashMap<>((Map<String, Object>) o));
			}
		}
		
		// 3. 학교마다 목표 내신, 수시만 ① 합격 통계 → ② 상담 표 추정 → ③ 없음
		if("SUSI".equals(type)) {
			List<AdmissionResult> results = admissionResultRepository
					.findByVerificationStatusAndAdmPeriodAndMember_StatsAgreeTrue("APPROVED", "SUSI");
			for(Map<String, Object> t : targets) {
				// 3-1. 우리 합격 통계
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
		}
		
		// 4. 기준 학교 - 목표 내신 있는 첫번째 없으면 -1
		int baseIdx = -1;
		for(int i = 0; i < targets.size(); i++) {
			if(targets.get(i).get("naesin") != null) {
				baseIdx = i; break;
			}
		}
		
		// 5. 남은 학기 - 지금 학기부터 3-2까지
		String now = nowSem(memberId);
		List<Map<String, Object>> sems = new ArrayList<>();
		boolean started = (now == null);
		for(String sem : SEMESTERS) {
			if(sem.equals(now)) started = true;
			if(!started) continue;
			Map<String, Object> one = new HashMap<>();
			one.put("sem", sem);
			one.put("label", sem.charAt(0) + "학년 " + sem.charAt(2) + "학기");
			one.put("vacation", "3-2".equals(sem) ? null : (sem.endsWith("-1") ?
					"여름방학" : "겨울방학"));
			sems.add(one);
		}
		
		// 6. 파이썬 - 학기별 목표 한 줄 + 할일 + 방학 할일
		Map<String, Object> pyBody = new HashMap<>();
		pyBody.put("type", type);
		pyBody.put("nowSem", now);
		pyBody.put("semesters", sems);
		pyBody.put("actual", semesterMap(schoolScoreRepository.findByMember_MemberIdIn(Collections.singletonList(memberId))));
		pyBody.put("targets", targets);
		pyBody.put("summaries", summaries);
		Map<String, Object> py = new RestTemplate()
				.postForObject("http://localhost:8001/consult/roadmap", pyBody, Map.class);
		if(py == null || py.get("error") != null || py.get("semesters") == null) {
			throw new Exception("로드맵 생성 실패 " + (py == null ? "응답 없음" : py.get("error")));
		}			
		
		
		// 7. 이전 지금 버전 → 기록으로 (먼저 반영해야 지금 버전 중복 오류 안 남)
		for(Roadmap r : roadmapRepository.findByMember_MemberIdAndTypeOrderByCreatedAtDesc(memberId, type)) {
			if(Boolean.TRUE.equals(r.getIsCurrent())) r.setIsCurrent(false);
		}
		roadmapRepository.flush();
		
		// 8. 새 버전 저장
		Map<String, Object> content = new HashMap<>();
		content.put("targets", targets);
		content.put("baseIdx", baseIdx);
		content.put("semesters", py.get("semesters"));
		
		Map<String, Object> base = baseIdx >= 0
				? targets.get(baseIdx)
				: (targets.isEmpty() ? null : targets.get(0));
		String targetText = base == null
				? null
				: base.get("univ") + " " + base.get("major");
		if(targetText != null && targetText.length() > 300)
			targetText = targetText.substring(0, 300);			
		
		Roadmap saved = roadmapRepository.save(Roadmap.builder()
				.member(memberRepository.findById(memberId).orElseThrow(()
						-> new Exception("회원 없음")))
				.type(type)
				.isCurrent(true)
				.targetText(targetText)
				.content(objectMapper.writeValueAsString(content))
				.consultIds(objectMapper.writeValueAsString(consultIds))
				.build());
		
		// 9. 화면용으로 바로 돌려줌
		return roadmapDetail(memberId, type, saved.getRoadmapId());
	}	
	
	
	// 상담 표에서 이 학교 · 학과의 내신 글자 찾기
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

	private double round2(double v) {
		return Math.round(v * 100) / 100.0;
	}
	
	
	// 공백 빼고 같은 글자인지
	private boolean same(Object a, Object b) {
		if(a == null || b == null) return false;
		return a.toString().replace(" ", "").equals(b.toString().replace(" ", ""));
	}	
		
}