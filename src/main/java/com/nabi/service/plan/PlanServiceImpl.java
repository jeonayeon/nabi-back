package com.nabi.service.plan;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.dto.PlanDto;
import com.nabi.entity.ExamSchedule;
import com.nabi.entity.ExamScheduleSubject;
import com.nabi.entity.Plan;
import com.nabi.entity.Study;
import com.nabi.entity.SubjectPlan;
import com.nabi.repository.ExamScheduleRepository;
import com.nabi.repository.ExamScheduleSubjectRepository;
import com.nabi.repository.PlanQueryRepository;
import com.nabi.repository.PlanRepository;
import com.nabi.repository.PlanWeekCheckRepository;
import com.nabi.repository.StudyRepository;

@Service
public class PlanServiceImpl implements PlanService {
	
	@Autowired
	private PlanWeekCheckRepository planWeekCheckRepository;

	@Autowired
	private PlanWeekCheckService planWeekCheckService;
	
	@Autowired
	private PlanRepository planRepository;
	
	@Autowired
	private StudyRepository studyRepository;
	
	@Autowired
	private PlanQueryRepository planQueryRepository;
	
	@Autowired
	private ExamScheduleRepository examScheduleRepository;
	
	@Autowired
	private ExamScheduleSubjectRepository examScheduleSubjectRepository;
	
	
	

	@Transactional(readOnly = true)
	@Override
	public Map<String, Object> week(Long memberId, String type, LocalDate date) throws Exception {
		LocalDate monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		LocalDate sunday = date.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
		return planView(memberId, type, monday, sunday);
	}

	// 월간: date가 속한 달을 달력 칸 그대로(첫 주 월요일 ~ 마지막 주 일요일) 조회. 응답은 주간과 같고 monthStart/monthEnd가 더 있다
	@Transactional(readOnly = true)
	@Override
	public Map<String, Object> month(Long memberId, String type, LocalDate date) throws Exception {
		LocalDate first = date.withDayOfMonth(1);
		LocalDate last = date.with(TemporalAdjusters.lastDayOfMonth());
		Map<String, Object> result = planView(memberId, type,
				first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
				last.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)));
		result.put("monthStart", first);
		result.put("monthEnd", last);
		return result;
	}

	// 주간·월간 공통: 진행 중 플랜 정보와 monday~sunday 사이의 할 일·시험 (weekStart/weekEnd = 조회한 범위)
	private Map<String, Object> planView(Long memberId, String type, LocalDate monday, LocalDate sunday) throws Exception {
		if (!type.equals("NAESIN") && !type.equals("JEONGSI")) {
			throw new IllegalArgumentException("플랜 타입이 올바르지 않습니다: " + type);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		PlanDto activePlan = planRepository.selectActivePlan(memberId, type)
				.orElseThrow(() -> new Exception(("JEONGSI".equals(type) ? "정시" : "내신") + "플랜 조회 오류"))
				.toDto();
		result.put("planName", activePlan.getName());
		result.put("planStartDate", activePlan.getStartDate());
		result.put("planEndDate", activePlan.getEndDate());
		result.put("planId", activePlan.getPlanId());

		// [주간 점검] 이번 주(오늘 기준 월요일) 점검이 아직 없거나 PENDING이면 true. 플랜 첫 주에는 false
		result.put("isWeekCheck",
				planWeekCheckService.isDue(activePlan.getPlanId(), activePlan.getStartDate(), activePlan.getEndDate()));

		// 지난 플랜: 제목과 기간만
		List<Map<String, Object>> pastPlanList = new ArrayList<>();
		for (Plan p : planRepository.findByMember_MemberIdAndPlanTypeAndStatusNotOrderByStartDateDesc(memberId, type, "ACTIVE")) {
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("planId", p.getPlanId());
			one.put("name", p.getName());
			one.put("startDate", p.getStartDate());
			one.put("endDate", p.getEndDate());
			pastPlanList.add(one);
		}
		result.put("pastPlanList", pastPlanList);

		// 과목 플랜 id → 과목 코드 (없는 과목은 넣지 않는다)
		Map<Long, String> subjectOf = new HashMap<>();
		if (activePlan.getKorSubjectPlanId() != null) subjectOf.put(activePlan.getKorSubjectPlanId(), "KOREAN");
		if (activePlan.getEngSubjectPlanId() != null) subjectOf.put(activePlan.getEngSubjectPlanId(), "ENGLISH");
		if (activePlan.getMathSubjectPlanId() != null) subjectOf.put(activePlan.getMathSubjectPlanId(), "MATH");
		// 이 플랜의 과목 (할 일 추가 팝업의 과목 칩): 국영수 순
		List<String> subjects = new ArrayList<>();
		if (activePlan.getKorSubjectPlanId() != null) subjects.add("KOREAN");
		if (activePlan.getEngSubjectPlanId() != null) subjects.add("ENGLISH");
		if (activePlan.getMathSubjectPlanId() != null) subjects.add("MATH");
		result.put("subjects", subjects);

		// 이번주 할 일: 월~일(월간이면 달력 범위), 플랜 id로 조회
		List<Map<String, Object>> studyList = new ArrayList<>();
		for (Study s : studyRepository.findByPlan_PlanIdAndIsActiveTrueAndStudyDateBetweenOrderByStudyDateAscStudyIdAsc(
				activePlan.getPlanId(), monday, sunday)) {
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("studyId", s.getStudyId());
			one.put("subject", subjectOf.get(s.getSubjectPlan().getSubjectPlanId()));
			one.put("category", s.getCategory());
			one.put("hasProblem", s.getHasProblem());

			// 학습 제안 원본 및 출처
			one.put("sourceSuggestId", s.getSourceSuggest() == null
			        ? null : s.getSourceSuggest().getSuggestId());

			one.put("originType", s.getSourceSuggest() == null
			        ? null : s.getSourceSuggest().getOriginType());

			one.put("title", s.getTitle());
			one.put("studyDate", s.getStudyDate());
			one.put("estMinutes", s.getEstMinutes());
			one.put("checked", s.getChecked());
			studyList.add(one);
		}
		result.put("weekStart", monday);
		result.put("weekEnd", sunday);
		result.put("studyList", studyList);

		// 시험: 플랜의 목표 시험(end_exam) 중 이번 주에 시험일이 있는 것만. 그날 무슨 시험인지만 준다
		List<Map<String, Object>> exams = new ArrayList<>();
		ExamSchedule endExam = activePlan.getEndExamId() == null ? null
				: examScheduleRepository.findById(activePlan.getEndExamId()).orElse(null);
		if (endExam != null) {
			List<ExamScheduleSubject> subjectExams = examScheduleSubjectRepository
					.findBySchedule_ScheduleIdAndExamDateBetweenOrderByExamDateAsc(endExam.getScheduleId(), monday, sunday);
			if (!subjectExams.isEmpty()) {
				// 과목별 시험일이 있으면 과목마다 한 건
				for (ExamScheduleSubject es : subjectExams) {
					Map<String, Object> one = new LinkedHashMap<>();
					one.put("examDate", es.getExamDate());
					one.put("subject", es.getSubjectCode() == null ? null : es.getSubjectCode().getSubjectCode());
					one.put("examName", endExam.getExamName());
					exams.add(one);
				}
			} else if (endExam.getStartDate() != null
					&& examScheduleSubjectRepository.findBySchedule_ScheduleIdOrderByExamDateAsc(endExam.getScheduleId()).isEmpty()) {
				// 과목 행이 없는 시험(정시 등): 시험 기간의 날마다 한 건 (과목 없음)
				LocalDate examEnd = endExam.getEndDate() == null ? endExam.getStartDate() : endExam.getEndDate();
				for (LocalDate d = endExam.getStartDate(); !d.isAfter(examEnd); d = d.plusDays(1)) {
					if (d.isBefore(monday) || d.isAfter(sunday)) continue;
					Map<String, Object> one = new LinkedHashMap<>();
					one.put("examDate", d);
					one.put("subject", null);
					one.put("examName", endExam.getExamName());
					exams.add(one);
				}
			}
		}
		result.put("exams", exams);
		// D-day 기준일: 1단계에서 고른 시험이 끝나는 날. 시험 없이 직접 정한 플랜은 null (화면이 planEndDate로 센다)
		result.put("endExamDate", endExam == null ? null : (endExam.getEndDate() == null ? endExam.getStartDate() : endExam.getEndDate()));
		return result;
	}




	@Override
	public boolean isActive(Long memberId, String type) {
		if (!type.equals("NAESIN") && !type.equals("JEONGSI")) {
			throw new IllegalArgumentException("플랜 타입이 올바르지 않습니다: " + type);
		}
		return planRepository.existsByMember_MemberIdAndPlanTypeAndStatus(memberId, type, "ACTIVE");
	}




	@Override
	public List<Map<String, Object>> pastPlan(Long memberId, String type) throws Exception {
		List<PlanDto> pastPlanlanList = planRepository.findByMember_MemberIdAndPlanTypeAndStatusNotOrderByStartDateDesc(memberId, type, "ACTIVE")
				.stream()
				.map(plan->plan.toDto())
				.collect(Collectors.toList());
		List<Map<String, Object>> list = new ArrayList<>();
		for(PlanDto p : pastPlanlanList) {
			Map<String, Object> map = new HashMap<>();
			map.put("planId", p.getPlanId());
			map.put("name", p.getName());
			map.put("startDate", p.getStartDate());
			map.put("endDate", p.getEndDate());
			list.add(map);
		} 
		return list;
	}

	@Transactional
	@Override
	public Long planEnd(Long memberId, Long planId, String type) throws Exception {
		return planQueryRepository.endPlan(memberId, planId, type);		
	}



	@Transactional
	@Override
	public Long check(Long memberId, Long studyId, boolean checked, String type) throws Exception {
		if (!"NAESIN".equals(type) && !"JEONGSI".equals(type)) {
			throw new IllegalArgumentException("플랜 종류가 올바르지 않습니다: " + type);
		}
		long changed = planQueryRepository.setStudyChecked(memberId, studyId, checked, type);
		if (changed == 0) {
			// 없는 할 일, 다른 사람의 할 일, 끝난 플랜, 다른 종류 플랜, 지워진 할 일
			throw new IllegalArgumentException("바꿀 수 있는 할 일이 아닙니다: " + studyId);
		}
		return changed;
	}

	@Transactional(readOnly = true)
	@Override
	public Map<String, Object> todoDetail(Long memberId, Long studyId, String type) throws Exception {
		if (!"NAESIN".equals(type) && !"JEONGSI".equals(type)) {
			throw new IllegalArgumentException("플랜 종류가 올바르지 않습니다: " + type);
		}
		// 이 할 일 (없거나 볼 수 없는 할 일이면 리포지토리가 예외)
		Map<String, Object> result = planQueryRepository.getTodoDetail(memberId, studyId, type);

		// 과목 플랜 id → 과목 코드
		Long planId = (Long) result.get("planId");
		PlanDto planDto = planRepository.findById(planId)
				.orElseThrow(() -> new IllegalArgumentException("플랜이 없습니다: " + planId))
				.toDto();
		Map<Long, String> subjectOf = new HashMap<>();
		if (planDto.getKorSubjectPlanId() != null) subjectOf.put(planDto.getKorSubjectPlanId(), "KOREAN");
		if (planDto.getEngSubjectPlanId() != null) subjectOf.put(planDto.getEngSubjectPlanId(), "ENGLISH");
		if (planDto.getMathSubjectPlanId() != null) subjectOf.put(planDto.getMathSubjectPlanId(), "MATH");

		// 같은 날 할 일: 이 할 일의 날짜 기준 (오늘 기준이 아님)
		LocalDate studyDate = (LocalDate) result.get("studyDate");
		List<Map<String, Object>> dayStudyList = new ArrayList<>();
		for (Study s : studyRepository.findByPlan_PlanIdAndIsActiveTrueAndStudyDateBetweenOrderByStudyDateAscStudyIdAsc(
				planId, studyDate, studyDate)) {
			Map<String, Object> one = new LinkedHashMap<>();
			one.put("studyId", s.getStudyId());
			one.put("subject", subjectOf.get(s.getSubjectPlan().getSubjectPlanId()));
			one.put("title", s.getTitle());
			one.put("estMinutes", s.getEstMinutes());
			one.put("checked", s.getChecked());
			dayStudyList.add(one);
		}
		result.put("dayStudyList", dayStudyList);
		// [끝난 플랜] 학습하기를 열 수 있는지: 진행 중이거나, 끝났어도 개념 카드를 이미 만든 할 일 (끝난 플랜은 AI로 새로 만들지 않는다)
		Study self = studyRepository.findById(studyId).orElse(null);
		boolean conceptMade = self != null && self.getSourceSuggest() != null && self.getSourceSuggest().getConceptCreatedAt() != null;
		result.put("canStudy", "ACTIVE".equals(planDto.getStatus()) || conceptMade);
		return result;
	}

	/** 메모 최대 글자 수 (화면 입력칸도 같은 값) */
	private static final int MEMO_MAX = 1000;

	@Transactional
	@Override
	public String saveMemo(Long memberId, Long studyId, String memo, String type) throws Exception {
		if (!"NAESIN".equals(type) && !"JEONGSI".equals(type)) {
			throw new IllegalArgumentException("플랜 종류가 올바르지 않습니다: " + type);
		}
		String value = memo == null ? null : memo.trim();
		if (value != null && value.isEmpty()) value = null;   // 다 지우고 저장하면 메모 없음
		if (value != null && value.length() > MEMO_MAX) {
			throw new IllegalArgumentException("메모는 " + MEMO_MAX + "자까지 쓸 수 있습니다");
		}
		long changed = planQueryRepository.setStudyMemo(memberId, studyId, value, type);
		if (changed == 0) {
			// 없는 할 일, 다른 사람의 할 일, 끝난 플랜, 다른 종류 플랜, 지워진 할 일
			throw new IllegalArgumentException("메모를 저장할 수 있는 할 일이 아닙니다: " + studyId);
		}
		return value;
	}

	/** 직접 추가한 할 일의 종류(화면 칩) → category 값은 "USER_" + 종류. 내신은 ETC(기타), 정시는 REVIEW(복습)를 쓴다 */
	private static final java.util.Set<String> USER_KINDS = java.util.Set.of("TEXTBOOK", "WORKBOOK", "LECTURE", "PRINT", "ETC", "REVIEW");
	private static final int TITLE_MAX = 100;
	private static final int ADD_MIN_MINUTES = 5;
	private static final int ADD_MAX_MINUTES = 600;

	@Transactional
	@Override
	public Map<String, Object> addStudy(Long memberId, Map<String, Object> body, String type) throws Exception {
		if (!"NAESIN".equals(type) && !"JEONGSI".equals(type)) {
			throw new IllegalArgumentException("플랜 종류가 올바르지 않습니다: " + type);
		}
		Plan plan = planRepository.selectActivePlan(memberId, type)
				.orElseThrow(() -> new IllegalArgumentException("진행 중인 플랜이 없습니다"));

		// 과목: 이 플랜에 있는 과목만
		String subject = body.get("subject") == null ? "" : String.valueOf(body.get("subject"));
		SubjectPlan subjectPlan = "KOREAN".equals(subject) ? plan.getKorSubjectPlan()
				: "ENGLISH".equals(subject) ? plan.getEngSubjectPlan()
				: "MATH".equals(subject) ? plan.getMathSubjectPlan()
				: null;
		if (subjectPlan == null) throw new IllegalArgumentException("이 플랜에 없는 과목입니다: " + subject);

		String kind = body.get("kind") == null ? "" : String.valueOf(body.get("kind"));
		if (!USER_KINDS.contains(kind)) throw new IllegalArgumentException("종류가 올바르지 않습니다: " + kind);

		String title = body.get("title") == null ? "" : String.valueOf(body.get("title")).trim();
		if (title.isEmpty()) throw new IllegalArgumentException("할 일을 적어 주세요");
		if (title.length() > TITLE_MAX) throw new IllegalArgumentException("할 일은 " + TITLE_MAX + "자까지 쓸 수 있습니다");

		// 날짜: 오늘(또는 플랜 시작일 중 늦은 날)부터 플랜 마지막 날까지
		LocalDate studyDate = LocalDate.parse(String.valueOf(body.get("studyDate")));
		LocalDate from = plan.getStartDate().isAfter(LocalDate.now()) ? plan.getStartDate() : LocalDate.now();
		if (studyDate.isBefore(from) || studyDate.isAfter(plan.getEndDate())) {
			throw new IllegalArgumentException("플랜 기간 안의 오늘 이후 날짜만 고를 수 있습니다: " + studyDate);
		}

		int minutes = Integer.parseInt(String.valueOf(body.get("estMinutes")));
		if (minutes < ADD_MIN_MINUTES || minutes > ADD_MAX_MINUTES) {
			throw new IllegalArgumentException("예상 시간은 " + ADD_MIN_MINUTES + "분부터 " + ADD_MAX_MINUTES + "분까지입니다");
		}

		String memo = body.get("memo") == null ? null : String.valueOf(body.get("memo")).trim();
		if (memo != null && memo.isEmpty()) memo = null;
		if (memo != null && memo.length() > MEMO_MAX) throw new IllegalArgumentException("메모는 " + MEMO_MAX + "자까지 쓸 수 있습니다");

		// 문제풀이가 있는 할 일인지: 추가 창의 체크 값. 안 오면 문제집(문제풀이) 종류만 true
		boolean hasProblem = body.get("hasProblem") instanceof Boolean ? (Boolean) body.get("hasProblem") : "WORKBOOK".equals(kind);

		Study saved = studyRepository.save(Study.builder()
				.studyGroupId(0L)                  // 저장 뒤 자기 id로 바꾼다 (직접 넣은 할 일은 혼자 한 묶음)
				.plan(plan)
				.subjectPlan(subjectPlan)
				.category("USER_" + kind)
				.hasProblem(hasProblem)
				.title(title)
				.studyDate(studyDate)
				.estMinutes(minutes)
				.memo(memo)
				.reason("직접 추가한 할 일이에요. 하려는 이유나 목표를 메모에 적어 두면 나중에 돌아볼 때 도움이 돼요.")
				.reasonTags("[\"직접 추가\"]")
				.build());
		saved.setStudyGroupId(saved.getStudyId());   // 같은 트랜잭션이라 변경 감지로 저장됨

		Map<String, Object> one = new LinkedHashMap<>();
		one.put("studyId", saved.getStudyId());
		one.put("subject", subject);
		one.put("category", saved.getCategory());
		one.put("hasProblem", saved.getHasProblem());
		one.put("title", saved.getTitle());
		one.put("studyDate", saved.getStudyDate());
		one.put("estMinutes", saved.getEstMinutes());
		one.put("checked", saved.getChecked());
		return one;
	}

}
