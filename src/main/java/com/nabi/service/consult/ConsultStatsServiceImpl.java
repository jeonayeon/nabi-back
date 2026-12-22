package com.nabi.service.consult;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.dto.AdmissionResultDto;
import com.nabi.dto.NotificationDto;
import com.nabi.entity.AdmissionResult;
import com.nabi.entity.Goal;
import com.nabi.entity.Member;
import com.nabi.entity.SchoolScore;
import com.nabi.entity.MockScoreArea;
import com.nabi.entity.RecordItem;
import com.nabi.entity.RecordKeyword;
import com.nabi.entity.SchoolScoreSubject;
import com.nabi.repository.AdmissionResultRepository;
import com.nabi.repository.GoalRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.MockScoreAreaRepository;
import com.nabi.repository.RecordItemRepository;
import com.nabi.repository.RecordKeywordRepository;
import com.nabi.repository.SchoolScoreRepository;
import com.nabi.repository.SchoolScoreSubjectRepository;
import com.nabi.service.aiLog.AiLogService;
import com.nabi.service.auth.MemberService;

@Service
@Transactional
public class ConsultStatsServiceImpl implements ConsultStatsService {

	@Autowired
	private GoalRepository goalRepository;
	@Autowired
	private SchoolScoreRepository schoolScoreRepository;
	@Autowired
	private MemberRepository memberRepository;
	@Autowired
	private AdmissionResultRepository admissionResultRepository;
	@Value("${dupload}")
	private String dupload;
	@Autowired
	private MemberService memberService;
	// [통계 상세] 추가: 합격자 과목 성적 · 모의고사 영역 · 학생부 비교 + AI 해석
	@Autowired
	private SchoolScoreSubjectRepository schoolScoreSubjectRepository;
	@Autowired
	private MockScoreAreaRepository mockScoreAreaRepository;
	@Autowired
	private RecordItemRepository recordItemRepository;
	@Autowired
	private RecordKeywordRepository recordKeywordRepository; // [통계 상세] 추가: 학생부 키워드
	@Autowired
	private AiLogService aiLogService;
	@Value("${gradeAiURL}")
	private String gradeAiURL;

	// 합격 결과 등록 - result[i] files[i]가 짝
	@Override
	public List<Long> regResult(Long memberId, List<AdmissionResultDto> results,
			List<MultipartFile> files, Boolean agree)
			throws Exception {
		// 통계 활용 동의 - 아직 안 했으면 이번에 체크해야 저장
		// 체크했으면 회원에 저장 (다음부턴 안 물어봄)
		Member member = memberRepository.findById(memberId)
				.orElseThrow(() -> new Exception("회원 정보가 없습니다"));
				
		if(!Boolean.TRUE.equals(member.getStatsAgree())) {
			if(!Boolean.TRUE.equals(agree)) throw new Exception("통계 활용에 동의해야 저장할 수 있습니다");
			member.setStatsAgree(true); // save 없이 트랜잭션 끝날 때 UPDATE
		}
		
		if(results == null || results.isEmpty()) {
			throw new Exception("지원한 학교가 없습니다");
		}
		
		if(files == null || files.size() != results.size()) {
			throw new IllegalArgumentException("학교마다 캡처가 1개씩 필요합니다");
		}
		
		List<Long> proofIds = new ArrayList<>();
		for(int i = 0; i < results.size(); i++) {
			AdmissionResultDto dto = results.get(i);
			
			// 프론트에서 온 값 중에서 사용자가 정하면 안되는 값음 비움
			dto.setProofId(null);
			dto.setMemberId(memberId);
			dto.setVerificationStatus(null);
			dto.setCouponStatus(null);
			dto.setRejectReason(null);
			dto.setReviewedAt(null);
			dto.setCreatedAt(null);
			dto.setReviewedBy(null);
			
			dto.setCaptureFile(saveFile(files.get(i), dto, memberId));
			
			AdmissionResult admisssion = admissionResultRepository.save(dto.toEntity());
			if(Boolean.TRUE.equals(admisssion.getEnrolled())) {
				onlyOneEnrolled(memberId, admisssion.getYear(), admisssion.getProofId());
			}
			proofIds.add(admisssion.getProofId());
		}
		
		// 관리자 전원에게 "검토할 합격 결과 생김" 알림 - 실패해도 등록은 그대로
		String firstUniv = results.get(0).getUnivName();
		String more = results.size() > 1
				? " 외 " + (results.size() - 1) + "곳" : "";
		for(Member admin : memberRepository.findByRole("ADMIN")) {
			try {
				NotificationDto notiDto = new NotificationDto();
				notiDto.setMemberId(admin.getMemberId());
				notiDto.setTitle("[합격 결과 검토] 새로운 합격 결과 등록");
				notiDto.setContent(member.getName() + " 학생이 "
						+ firstUniv + more + "의 합격 결과를 올렸어요");
				notiDto.setCategory("CERT");
				notiDto.setSentAt(LocalDateTime.now());
				notiDto.setLinkUrl("/admin/certs/list");
				memberService.firebaseSendMessage(notiDto);
			} catch(Exception e) {
				e.printStackTrace();
			}
		}
		
		return proofIds;
	}
	
	// 캡쳐 파일 저장 - 이미지, pdf
	private String saveFile(MultipartFile file, AdmissionResultDto dto, Long memberId) throws Exception {
		String type = file.getContentType();
		if(file.isEmpty() || type == null
				|| !(type.startsWith("image/") || type.equals("application/pdf"))) {
			throw new IllegalArgumentException("이미지나 PDF만 올릴 수 있습니다");
		}
		
		String original = file.getOriginalFilename();
		String ext = (original != null && original.contains("."))
				? original.substring(original.lastIndexOf(".")).toLowerCase()
				: "";
		
		// 학교 이름 · 합불은 사용자가 입력한 값이라 한글·영문·숫자만 남김 (경로 꼬임 방지)
		String school = clean(dto.getUnivName(), "학교");
		String result = clean(dto.getResult(), "결과");
		String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
		String saveName = school + "_" + result + "_" + memberId + "_" + time + ext;
	
		// aupload 폴더에 저장 - 처음엔 폴더가 없으니 만들기
				File dir = new File(dupload);
				if(!dir.exists()) dir.mkdirs();
				file.transferTo(new File(dir, saveName));
		// DB에는 파일 이름만
		return saveName;
	}
	
	// 파일 이름에 넣은 글자 정리 - 비었으면 기본값, 길면 자름
	private String clean(Object v, String def) {
		String s = v == null ? "" : String.valueOf(v).replaceAll("[^가-힣a-zA-Z0-9]", "");
		if(s.isEmpty()) return def;
		return s.length() > 30 ? s.substring(0, 30) : s;
	}

	// 합격 결과 목록
	@Override
	public List<AdmissionResultDto> resultList(Long memberId) throws Exception {
		return admissionResultRepository.findByMember_MemberIdOrderByCreatedAtDesc(memberId)
				.stream()
				.map(a -> a.toDto())
				.collect(Collectors.toList());
	}
	
	// 합격 결과 캡처 파일
	@Override
	public File captureFile(Long memberId, Long proofId) throws Exception {
		AdmissionResult result = admissionResultRepository.findById(proofId)
				.orElseThrow(() -> new Exception("합격 결과가 없습니다"));
		if(result.getCaptureFile() == null) {
			throw new Exception("캡처 파일이 없습니다");
		}
		
		File file = new File(dupload, result.getCaptureFile());		
		if(!file.exists()) throw new Exception("파일 없음");
		
		return file;
	}

	
	// 등록 학교는 한 곳만
	private void onlyOneEnrolled(Long memberId, Integer year, Long keepId) {
		for(AdmissionResult result : admissionResultRepository.findByMember_MemberIdAndYearAndEnrolledTrue(memberId, year)) {
			// save 없이 트랜잭션 끝날 때 UPDATE
			if(!result.getProofId().equals(keepId))
				result.setEnrolled(false);
		}
	}
	
	
	private AdmissionResult myPending(Long memberId, Long proofId) throws Exception {
		AdmissionResult result = admissionResultRepository.findById(proofId)
				.orElseThrow(() -> new Exception("합격 결과 없음"));
		if(result.getMember() == null || !memberId.equals(result.getMember().getMemberId())) {
			throw new Exception("내 결과만 수정 가능");
		}
		if(!"PENDING".equals(result.getVerificationStatus())) {
			throw new Exception("검토 끝난 결과는 수정 불가능");
		}
		return result;
	}
	
	
	// 수정
	@Override
	public void modResult(Long memberId, Long proofId, AdmissionResultDto dto, MultipartFile file) throws Exception {
		AdmissionResult result = myPending(memberId, proofId);
		
		// 사용자가 고칠 수 있는 값만 - 상태 · 검토 정보는 그대로
		result.setYear(dto.getYear());
		result.setAdmPeriod(dto.getAdmPeriod());
		result.setAdmType(dto.getAdmType());
		result.setEnrolled(dto.getEnrolled() == null ? false : dto.getEnrolled());
		if(Boolean.TRUE.equals(result.getEnrolled())) {
			onlyOneEnrolled(memberId, result.getYear(), result.getProofId());
		}
		result.setJeongsiGrade(dto.getJeongsiGrade());
		result.setMajorName(dto.getMajorName());
		result.setResult(dto.getResult());
		result.setSusiGrade(dto.getSusiGrade());
		result.setTrack(dto.getTrack());
		result.setUnivName(dto.getUnivName());
		
		// 파일 바꿈 - 새 파일 저장(이미지 · PDF 검사는 saveFile 안에서)
		// → 이름 교체 → 옛 파일 지움
		if(file != null && !file.isEmpty()) {
			String oldName = result.getCaptureFile();
			result.setCaptureFile(saveFile(file, dto, memberId));
			if(oldName != null) new File(dupload, oldName).delete();
		}
		// save 없이 트랜잭션 끝날 때 UPDATE
	}

	// 삭제
	@Override
	public void delResult(Long memberId, Long proofId) throws Exception {
		AdmissionResult result = myPending(memberId, proofId);
		String fileName = result.getCaptureFile();
		admissionResultRepository.delete(result);
		if(fileName != null) new File(dupload, fileName).delete();
	}

	
	
	// 비교 최소 인원
	private static final int MIN_SAMPLE = 5; 
	// 그래프 학기 순서
	private static final String[] SEMESTERS = {"1-1", "1-2", "2-1", "2-2", "3-1"}; 

	@Override
	public Map<String, Object> statsInfo(Long memberId, String period,
			String admType, String track, Double grade) throws Exception {
		if(grade == null) throw new Exception("성적을 먼저 등록해 주세요");
		boolean jeongsi = "JEONGSI".equals(period);
		double low = grade - 0.3;
		double high = grade + 0.3;

		List<AdmissionResult> base = baseList(period, jeongsi);
		List<Map<String, String>> goals = goalUnivs(memberId);

		// 1. 비교 그룹 - 내 성적 ±0.3 + 전형 · 계열 조건 (빈 값이면 전체)
		List<AdmissionResult> group = new ArrayList<>();
		for(AdmissionResult r : base) {
			double g = gradeOf(r, jeongsi);
			if(g < low || g > high) continue;
			if(admType != null && !admType.isEmpty() && !admType.equals(r.getAdmType())) continue;
			if(track != null && !track.isEmpty() && !track.equals(r.getTrack())) continue;
			group.add(r);
		}

		// 2. 졸업생 수 (한 사람이 여러 곳 지원하니까 회원 번호로 셈)
		Set<Long> members = new HashSet<>();
		int passCnt = 0;
		for(AdmissionResult r : group) {
			members.add(r.getMember().getMemberId());
			if("PASS".equals(r.getResult())) passCnt++;
		}

		Map<String, Object> map = new HashMap<>();
		map.put("grade", grade);
		map.put("low", round(low, 2));
		map.put("high", round(high, 2));
		map.put("total", members.size());
		map.put("minSample", MIN_SAMPLE);
		map.put("enough", members.size() >= MIN_SAMPLE);
		// 목표 학교는 내 성적대가 아니라 그 학교 합격자 전체 기준이라 표본 수와 상관없이 보냄
		map.put("targets", targetList(base, goals, admType, jeongsi));

		if(members.size() < MIN_SAMPLE) {
			map.put("rows", new ArrayList<>());
			return map;
		}
		map.put("passRate", Math.round(passCnt * 100.0 / group.size()));
		map.put("avgApply", round(group.size() / (double) members.size(), 1));
		map.put("avgPass", round(passCnt / (double) members.size(), 1));

		// 3. 대학 + 학과 + 전형별로 지원 · 합격 수 세기
		Map<String, Map<String, Object>> rowMap = new LinkedHashMap<>();
		for(AdmissionResult r : group) {
			String key = r.getUnivName() + "|" + r.getMajorName() + "|" + r.getAdmType();
			Map<String, Object> row = rowMap.get(key);
			if(row == null) {
				row = new HashMap<>();
				row.put("univName", r.getUnivName());
				row.put("majorName", r.getMajorName());
				row.put("admType", r.getAdmType());
				row.put("apply", 0);
				row.put("pass", 0);
				rowMap.put(key, row);
			}
			row.put("apply", (int) row.get("apply") + 1);
			if("PASS".equals(r.getResult())) row.put("pass", (int) row.get("pass") + 1);
		}

		// 4. 학과마다 합격률 + 합격자 성적 분포 + 내 목표인지
		List<Map<String, Object>> rows = new ArrayList<>(rowMap.values());
		for(Map<String, Object> row : rows) {
			String univ = (String) row.get("univName");
			String major = (String) row.get("majorName");
			row.put("rate", Math.round((int) row.get("pass") * 100.0 / (int) row.get("apply")));
			putDist(row, passGrades(base, univ, major, (String) row.get("admType"), jeongsi));
			row.put("isTarget", isGoal(goals, univ, major));
		}

		// 5. 지원 5명 미만 학과는 뺌 (표본이 적어서 합격률이 100% · 0%로 튐)
		//    → 합격 많은 순 → 지원 많은 순, 10개까지
		rows.removeIf(row -> (int) row.get("apply") < MIN_SAMPLE);
		rows.sort((a, b) -> {
			int c = Integer.compare((int) b.get("pass"), (int) a.get("pass"));
			return c != 0 ? c : Integer.compare((int) b.get("apply"), (int) a.get("apply"));
		});
		map.put("rows", rows.size() > 10 ? rows.subList(0, 10) : rows);
		return map;
	}

	// 학기별 내신 변화 - 수시 합격자만 (정시 합격자는 내신 흐름 의미가 적음)
	@Override
	public Map<String, Object> statsTrend(Long memberId, String univName, String majorName, String admType) throws Exception {
		List<AdmissionResult> base = baseList("SUSI", false);

		// 1. 이 학과 · 전형 합격자 회원 번호
		Set<Long> passIds = new HashSet<>();
		for(AdmissionResult r : base) {
			if(!"PASS".equals(r.getResult())) continue;
			if(!same(r.getUnivName(), univName) || !same(r.getMajorName(), majorName)) continue;
			if(!Objects.equals(r.getAdmType(), admType)) continue;
			passIds.add(r.getMember().getMemberId());
		}

		Map<String, Object> map = new HashMap<>();
		map.put("total", passIds.size());
		map.put("minSample", MIN_SAMPLE);
		map.put("enough", passIds.size() >= MIN_SAMPLE);
		// 내 학기별 성적 - { "1-1": 2.1, "1-2": 1.9 ... }
		map.put("me", semesterMap(schoolScoreRepository.findByMember_MemberIdIn(Collections.singletonList(memberId))));

		if(passIds.size() < MIN_SAMPLE) {
			map.put("points", new ArrayList<>());
			return map;
		}

		// 2. 학기마다 합격자 성적 모으기
		Map<String, List<Double>> bySem = new LinkedHashMap<>();
		for(String sem : SEMESTERS) bySem.put(sem, new ArrayList<>());
		for(SchoolScore s : schoolScoreRepository.findByMember_MemberIdIn(passIds)) {
			String key = s.getSchoolGrade() + "-" + s.getSemester();
			if(s.getAvgGrade() == null || !bySem.containsKey(key)) continue;
			bySem.get(key).add(s.getAvgGrade().doubleValue());
		}

		// 3. 학기마다 25% · 중간 · 75%
		List<Map<String, Object>> points = new ArrayList<>();
		for(Map.Entry<String, List<Double>> e : bySem.entrySet()) {
			List<Double> grades = e.getValue();
			Collections.sort(grades);
			Map<String, Object> p = new HashMap<>();
			p.put("sem", e.getKey());
			p.put("cnt", grades.size());
			if(!grades.isEmpty()) {
				p.put("p25", round(percentile(grades, 0.25), 2));
				p.put("p50", round(percentile(grades, 0.5), 2));
				p.put("p75", round(percentile(grades, 0.75), 2));
			}
			points.add(p);
		}
		map.put("points", points);
		return map;
	}

	// ========================================
	// [통계 상세] 추가: 고른 학과 · 전형 합격자와 나 비교 (전체 평균 하나 대신)
	//   수시: 과목군별 내신(학점 가중 평균) · 합격자가 많이 들은 선택과목 · 학생부 영역별 항목 수
	//   정시: 모의고사 영역별 평균 등급 · 탐구 선택과목 (학생부는 정시에서 거의 안 봐서 뺌)
	// ========================================
	private static final String[] SUSI_GROUPS = {"국어", "영어", "수학", "사회", "과학"};
	private static final String[] JEONGSI_GROUPS = {"국어", "수학", "영어", "탐구"};
	private static final String[] RECORD_AREAS = {"자율·자치활동", "동아리활동", "진로활동", "세특"};
	private static final int ELECTIVE_MIN_RATE = 20; // 합격자 20% 이상이 들은 과목만
	private static final int ELECTIVE_MAX = 8;

	@Override
	public Map<String, Object> statsDetail(Long memberId, String period, String univName,
			String majorName, String admType) throws Exception {
		boolean jeongsi = "JEONGSI".equals(period);
		List<AdmissionResult> base = baseList(jeongsi ? "JEONGSI" : "SUSI", jeongsi);

		// 1. 이 학과 · 전형 합격자 회원 번호 (전형이 비어 있으면 학과 전체)
		Set<Long> passIds = passIdsOf(base, univName, majorName, admType);
		boolean enough = passIds.size() >= MIN_SAMPLE;

		Map<String, Object> map = new HashMap<>();
		map.put("period", jeongsi ? "JEONGSI" : "SUSI");
		map.put("univName", univName);
		map.put("majorName", majorName);
		map.put("admType", admType);
		map.put("total", passIds.size());
		map.put("minSample", MIN_SAMPLE);
		map.put("enough", enough);

		List<Long> meIds = Collections.singletonList(memberId);
		if(jeongsi) {
			List<MockScoreArea> mine = mockScoreAreaRepository.findByMember_MemberIdIn(meIds);
			List<MockScoreArea> pass = enough ? mockScoreAreaRepository.findByMember_MemberIdIn(passIds) : new ArrayList<>();
			map.put("groups", groupRows(JEONGSI_GROUPS, enough ? mockGroups(pass) : null, mockGroups(mine).get(memberId)));
			map.put("electives", enough ? electiveRows(mockElectives(pass), passIds.size(), mockElectives(mine).keySet()) : new ArrayList<>());
			return map;
		}

		List<SchoolScoreSubject> mine = schoolScoreSubjectRepository.findByMember_MemberIdIn(meIds);
		List<SchoolScoreSubject> pass = enough ? schoolScoreSubjectRepository.findByMember_MemberIdIn(passIds) : new ArrayList<>();
		map.put("groups", groupRows(SUSI_GROUPS, enough ? naesinGroups(pass) : null, naesinGroups(mine).get(memberId)));
		map.put("electives", enough ? electiveRows(naesinElectives(pass), passIds.size(), naesinElectives(mine).keySet()) : new ArrayList<>());

		// 학생부 - 학생부를 올린 합격자만 평균에 넣음 (안 올린 사람을 0개로 세면 평균이 낮아짐)
		Map<Long, Map<String, Integer>> passRec = enough ? recordCounts(recordItemRepository.findByMember_MemberIdIn(passIds)) : new HashMap<>();
		Map<String, Integer> myRec = recordCounts(recordItemRepository.findByMember_MemberIdIn(meIds)).getOrDefault(memberId, new HashMap<>());
		List<Map<String, Object>> records = new ArrayList<>();
		for(String area : RECORD_AREAS) {
			Map<String, Object> row = new HashMap<>();
			row.put("area", area);
			if(!passRec.isEmpty()) {
				int sum = 0;
				for(Map<String, Integer> c : passRec.values()) sum += c.getOrDefault(area, 0);
				row.put("avg", round(sum / (double) passRec.size(), 1));
			}
			row.put("me", myRec.getOrDefault(area, 0));
			records.add(row);
		}
		map.put("records", records);
		map.put("recordTotal", passRec.size());
		return map;
	}

	// [통계 상세] 추가: 이 학과 · 전형 승인된 합격자 회원 번호
	private Set<Long> passIdsOf(List<AdmissionResult> base, String univName, String majorName, String admType) {
		Set<Long> passIds = new HashSet<>();
		for(AdmissionResult r : base) {
			if(!"PASS".equals(r.getResult())) continue;
			if(!same(r.getUnivName(), univName) || !same(r.getMajorName(), majorName)) continue;
			if(admType != null && !admType.isEmpty() && !Objects.equals(r.getAdmType(), admType)) continue;
			passIds.add(r.getMember().getMemberId());
		}
		return passIds;
	}

	// [통계 상세] 추가: 학생부 키워드 - 회원마다 AI로 한 번 뽑아 record_keyword에 저장
	//   학생부 항목 수가 저장할 때와 같으면 저장된 키워드를 그대로 씀 (AI 안 부름)
	//   합격 인증이 새로 승인되면 그 학과를 처음 열 때 새 합격자 것만 추가로 뽑음
	private static final int KEYWORD_BATCH = 5;      // AI 한 번에 보낼 회원 수 (설명까지 받아 답이 길어서 5명씩)
	private static final int KEYWORD_ITEM_MAX = 80;  // 회원 한 명당 보낼 학생부 항목 최대 수
	private static final int KEYWORD_MIN_RATE = 20;  // 합격자 20% 이상에게 있는 키워드만
	private static final int KEYWORD_MAX = 8;

	// [통계 상세] 수정: 트랜잭션 밖에서 실행 - 안에서 키워드 저장 · 조회가 실패하면 잡아도 전체가 rollback-only가 돼서
	//   "Transaction silently rolled back" 오류가 남 · AI 호출이 길어 DB 연결을 오래 잡지 않게 하려는 것도 있음
	//   (저장 · 조회는 리포지토리가 각자 트랜잭션으로 처리)
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@Override
	public Map<String, Object> statsKeywords(Long memberId, String univName, String majorName, String admType) throws Exception {
		Set<Long> passIds = passIdsOf(baseList("SUSI", false), univName, majorName, admType);
		if(passIds.size() < MIN_SAMPLE) {
			throw new Exception("이 학과 합격자가 아직 적어서 키워드를 보여 드릴 수 없어요");
		}
		Set<Long> all = new HashSet<>(passIds);
		all.add(memberId);
		Map<Long, List<Map<String, String>>> kw = keywordsOf(memberId, all);

		// 키워드별로 모음 - 합격자 수 · 나온 곳(영역) 수 · 내용 설명
		//   합격자 중 키워드가 있는 사람 기준으로 비율 (학생부를 안 올린 합격자는 뺌)
		Map<String, String> label = new HashMap<>();                 // 띄어쓰기 뺀 키 → 화면에 보일 글자
		Map<String, Integer> cnt = new HashMap<>();
		Map<String, Map<String, Integer>> areaCnt = new HashMap<>(); // 키 → 영역 → 몇 번
		Map<String, Map<String, Integer>> whatCnt = new HashMap<>(); // 키 → 내용 설명 → 몇 번
		int withKw = 0;
		for(Long id : passIds) {
			List<Map<String, String>> list = kw.getOrDefault(id, new ArrayList<>());
			if(list.isEmpty()) continue;
			withKw++;
			Set<String> seen = new HashSet<>();
			for(Map<String, String> k : list) {
				String key = keyOf(k.get("k"));
				if(key.isEmpty() || !seen.add(key)) continue;
				label.putIfAbsent(key, k.get("k").trim());
				cnt.merge(key, 1, Integer::sum);
				if(k.get("area") != null && !k.get("area").isEmpty())
					areaCnt.computeIfAbsent(key, x -> new HashMap<>()).merge(k.get("area"), 1, Integer::sum);
				if(k.get("what") != null && !k.get("what").isEmpty())
					whatCnt.computeIfAbsent(key, x -> new HashMap<>()).merge(k.get("what"), 1, Integer::sum);
			}
		}
		// 내 키워드 - 키 → 내 내용 설명
		Map<String, String> mine = new HashMap<>();
		List<String> myLabels = new ArrayList<>();
		for(Map<String, String> k : kw.getOrDefault(memberId, new ArrayList<>())) {
			mine.putIfAbsent(keyOf(k.get("k")), k.get("what") == null ? "" : k.get("what"));
			myLabels.add(k.get("k"));
		}

		List<Map<String, Object>> rows = new ArrayList<>();
		for(Map.Entry<String, Integer> e : cnt.entrySet()) {
			int rate = (int) Math.round(e.getValue() * 100.0 / withKw);
			if(rate < KEYWORD_MIN_RATE) continue;
			Map<String, Object> row = new HashMap<>();
			row.put("keyword", label.get(e.getKey()));
			row.put("rate", rate);
			row.put("mine", mine.containsKey(e.getKey()));
			row.put("myWhat", mine.get(e.getKey()));
			row.put("areas", topKeys(areaCnt.get(e.getKey()), 2));     // 주로 나온 곳 2개까지
			row.put("examples", topKeys(whatCnt.get(e.getKey()), 2));  // 많이 나온 내용 2개까지
			rows.add(row);
		}
		rows.sort((x, y) -> Integer.compare((int) y.get("rate"), (int) x.get("rate")));

		Map<String, Object> map = new HashMap<>();
		map.put("total", passIds.size());
		map.put("keywordTotal", withKw);
		map.put("keywords", rows.size() > KEYWORD_MAX ? new ArrayList<>(rows.subList(0, KEYWORD_MAX)) : rows);
		map.put("myKeywords", myLabels);
		return map;
	}

	// 키워드 비교용 키 - 띄어쓰기 뺌
	private String keyOf(String k) {
		return k == null ? "" : k.replace(" ", "");
	}

	// 많이 나온 순으로 n개
	private List<String> topKeys(Map<String, Integer> m, int n) {
		List<String> out = new ArrayList<>();
		if(m == null) return out;
		m.entrySet().stream()
				.sorted((x, y) -> Integer.compare(y.getValue(), x.getValue()))
				.limit(n)
				.forEach(e -> out.add(e.getKey()));
		return out;
	}

	// 회원들 키워드 - 저장된 게 없거나 학생부 항목 수가 바뀐 회원만 AI로 뽑아 저장
	//   저장 형식: [{"k":키워드, "area":나온 곳, "what":내용 한 줄}] (예전 형식 ["키워드"]이면 다시 뽑음)
	private Map<Long, List<Map<String, String>>> keywordsOf(Long callerId, Set<Long> memberIds) throws Exception {
		Map<Long, List<RecordItem>> items = new HashMap<>();
		for(RecordItem i : recordItemRepository.findByMember_MemberIdIn(memberIds)) {
			items.computeIfAbsent(i.getMember().getMemberId(), k -> new ArrayList<>()).add(i);
		}
		Map<Long, RecordKeyword> saved = new HashMap<>();
		for(RecordKeyword k : recordKeywordRepository.findAllById(memberIds)) saved.put(k.getMemberId(), k);

		ObjectMapper om = new ObjectMapper();
		Map<Long, List<Map<String, String>>> out = new HashMap<>();
		List<Long> need = new ArrayList<>();
		for(Long id : memberIds) {
			List<RecordItem> list = items.getOrDefault(id, new ArrayList<>());
			if(list.isEmpty()) { out.put(id, new ArrayList<>()); continue; } // 학생부 없음
			RecordKeyword k = saved.get(id);
			List<Map<String, String>> savedKw = null;
			if(k != null && k.getRecordCount() != null && k.getRecordCount() == list.size()) {
				try {
					savedKw = om.readValue(k.getKeywords(), new TypeReference<List<Map<String, String>>>() {});
				} catch(Exception e) {
					savedKw = null; // 예전 형식(글자 목록) → 다시 뽑음
				}
			}
			if(savedKw != null) out.put(id, savedKw);
			else need.add(id);
		}

		// 새로 뽑을 회원 - 몇 명씩 묶어서 AI 한 번에
		for(int from = 0; from < need.size(); from += KEYWORD_BATCH) {
			List<Long> batch = need.subList(from, Math.min(from + KEYWORD_BATCH, need.size()));
			List<Map<String, Object>> students = new ArrayList<>();
			for(Long id : batch) {
				List<Map<String, String>> recs = new ArrayList<>();
				for(RecordItem i : items.get(id)) {
					if(recs.size() >= KEYWORD_ITEM_MAX) break;
					Map<String, String> one = new HashMap<>();
					one.put("tab", i.getTab());
					one.put("area", i.getArea());
					one.put("title", i.getTitle());
					recs.add(one);
				}
				Map<String, Object> st = new HashMap<>();
				st.put("id", String.valueOf(id));
				st.put("records", recs);
				students.add(st);
			}
			Map<String, Object> body = new HashMap<>();
			body.put("students", students);
			// 기록은 입시 컨설팅 코드로 (차감 없이 사용량만 기록)
			Map<String, Object> py = aiLogService.post(callerId, "AI_ADMISSION", gradeAiURL + "/consult/record-keywords", body);
			if(py == null || py.get("error") != null || !(py.get("keywords") instanceof Map)) {
				System.out.println("[학생부 키워드] AI 실패 - 이번엔 빼고 보여 줌");
				continue;
			}
			@SuppressWarnings("unchecked")
			Map<String, Object> res = (Map<String, Object>) py.get("keywords");
			for(Long id : batch) {
				Object v = res.get(String.valueOf(id));
				if(!(v instanceof List)) continue;
				List<Map<String, String>> list = new ArrayList<>();
				for(Object o : (List<?>) v) {
					if(!(o instanceof Map)) continue;
					Map<?, ?> m = (Map<?, ?>) o;
					if(m.get("k") == null || m.get("k").toString().trim().isEmpty()) continue;
					Map<String, String> one = new HashMap<>();
					one.put("k", m.get("k").toString().trim());
					one.put("area", m.get("area") == null ? "" : m.get("area").toString().trim());
					one.put("what", m.get("what") == null ? "" : m.get("what").toString().trim());
					list.add(one);
				}
				String json = om.writeValueAsString(list);
				if(json.length() > 1000) continue; // 칸 크기 넘으면 저장 안 함
				recordKeywordRepository.save(RecordKeyword.builder()
						.memberId(id).keywords(json).recordCount(items.get(id).size()).build());
				out.put(id, list);
			}
		}
		return out;
	}

	// [통계 상세] 수정: 개인 총평 - 학생부 키워드 + 내 성적 · 내 학생부 활동 이름으로 두 문장
	//   (숫자는 화면 그래프에 있으니 다시 읽지 않고 결론 · 할 일만)
	@Transactional(propagation = Propagation.NOT_SUPPORTED) // [통계 상세] 수정: 위 statsKeywords와 같은 이유
	@Override
	public Map<String, Object> statsComment(Long memberId, String period, String univName,
			String majorName, String admType) throws Exception {
		Map<String, Object> detail = statsDetail(memberId, period, univName, majorName, admType);
		if(!Boolean.TRUE.equals(detail.get("enough"))) {
			throw new Exception("이 학과 합격자가 아직 적어서 해석할 수 없어요");
		}

		Map<String, Object> body = new HashMap<>(detail);
		List<Map<String, String>> myRecords = new ArrayList<>();
		if(!"JEONGSI".equals(detail.get("period"))) {
			// 학과 합격자 학생부 키워드 (저장된 걸 쓰므로 보통 AI 안 부름)
			try {
				body.put("recordKeywords", statsKeywords(memberId, univName, majorName, admType));
			} catch(Exception e) {
				System.out.println("[통계 해석] 키워드 없이 진행 - " + e.getMessage());
			}
			for(RecordItem i : recordItemRepository.findByMember_MemberIdOrderByGradePeriodDesc(memberId)) {
				if(myRecords.size() >= 60) break; // 너무 길면 자름
				Map<String, String> one = new HashMap<>();
				one.put("tab", i.getTab());
				one.put("area", i.getArea());
				one.put("title", i.getTitle());
				one.put("gradePeriod", i.getGradePeriod());
				myRecords.add(one);
			}
		}
		body.put("myRecords", myRecords);

		// 기록은 입시 컨설팅 코드로 (차감 없이 사용량만 기록)
		Map<String, Object> py = aiLogService.post(memberId, "AI_ADMISSION", gradeAiURL + "/consult/stats-comment", body);
		if(py == null || py.get("error") != null || py.get("summary") == null) {
			throw new Exception("AI 해석을 만들지 못했어요 · 잠시 후 다시 눌러 주세요");
		}
		return py;
	}

	// 과목군마다 합격자 25% · 중간 · 75% + 내 값
	private List<Map<String, Object>> groupRows(String[] names, Map<Long, Map<String, double[]>> pass, Map<String, double[]> me) {
		List<Map<String, Object>> rows = new ArrayList<>();
		for(String name : names) {
			Map<String, Object> row = new HashMap<>();
			row.put("name", name);
			List<Double> vals = new ArrayList<>();
			if(pass != null) {
				for(Map<String, double[]> g : pass.values()) {
					double[] a = g.get(name);
					if(a != null && a[1] > 0) vals.add(a[0] / a[1]);
				}
			}
			Collections.sort(vals);
			row.put("cnt", vals.size());
			if(!vals.isEmpty()) {
				row.put("p25", round(percentile(vals, 0.25), 2));
				row.put("p50", round(percentile(vals, 0.5), 2));
				row.put("p75", round(percentile(vals, 0.75), 2));
			}
			double[] m = me == null ? null : me.get(name);
			row.put("me", m != null && m[1] > 0 ? round(m[0] / m[1], 2) : null);
			rows.add(row);
		}
		return rows;
	}

	// 내신: 회원 → 과목군 → {등급×학점 합, 학점 합}
	private Map<Long, Map<String, double[]>> naesinGroups(List<SchoolScoreSubject> list) {
		Map<Long, Map<String, double[]>> map = new HashMap<>();
		for(SchoolScoreSubject s : list) {
			if(s.getRankGrade() == null || s.getCredit() == null || s.getCredit() <= 0) continue;
			String g = groupOf(s.getSubject());
			if(g == null) continue;
			double[] a = map.computeIfAbsent(s.getMember().getMemberId(), k -> new HashMap<>())
					.computeIfAbsent(g, k -> new double[2]);
			a[0] += s.getRankGrade() * s.getCredit();
			a[1] += s.getCredit();
		}
		return map;
	}

	// 정시: 회원 → 영역 → {등급 합, 시험 수}
	private Map<Long, Map<String, double[]>> mockGroups(List<MockScoreArea> list) {
		Map<Long, Map<String, double[]>> map = new HashMap<>();
		for(MockScoreArea a : list) {
			if(a.getGrade() == null || a.getArea() == null) continue;
			String area = a.getArea().replace(" ", "");
			String g = area.contains("한국사") ? null
					: (area.equals("국어") || area.equals("수학") || area.equals("영어")) ? area : "탐구";
			if(g == null) continue;
			double[] v = map.computeIfAbsent(a.getMember().getMemberId(), k -> new HashMap<>())
					.computeIfAbsent(g, k -> new double[2]);
			v[0] += a.getGrade();
			v[1] += 1;
		}
		return map;
	}

	// 내신 선택과목: 과목 이름 → 들은 회원 (공통 · 통합 과목, 체육 · 예술은 뺌)
	private Map<String, Set<Long>> naesinElectives(List<SchoolScoreSubject> list) {
		Map<String, Set<Long>> map = new HashMap<>();
		for(SchoolScoreSubject s : list) {
			if(s.getSubject() == null) continue;
			if(s.getSubjectType() != null && !"보통교과".equals(s.getSubjectType())) continue;
			String n = s.getSubject().replace(" ", "");
			if(n.isEmpty() || n.contains("공통") || n.contains("통합") || n.contains("한국사") || n.contains("과학탐구실험")) continue;
			map.computeIfAbsent(n, k -> new HashSet<>()).add(s.getMember().getMemberId());
		}
		return map;
	}

	// 정시 선택과목: 모의고사 선택 과목(미적분, 물리학Ⅰ 등) → 고른 회원
	private Map<String, Set<Long>> mockElectives(List<MockScoreArea> list) {
		Map<String, Set<Long>> map = new HashMap<>();
		for(MockScoreArea a : list) {
			if(a.getElective() == null) continue;
			String n = a.getElective().replace(" ", "");
			if(n.isEmpty()) continue;
			map.computeIfAbsent(n, k -> new HashSet<>()).add(a.getMember().getMemberId());
		}
		return map;
	}

	// 합격자가 많이 들은 과목 순 - 20% 이상만, 8개까지, 나도 들었는지
	private List<Map<String, Object>> electiveRows(Map<String, Set<Long>> pass, int total, Set<String> mine) {
		List<Map<String, Object>> rows = new ArrayList<>();
		for(Map.Entry<String, Set<Long>> e : pass.entrySet()) {
			int rate = (int) Math.round(e.getValue().size() * 100.0 / total);
			if(rate < ELECTIVE_MIN_RATE) continue;
			Map<String, Object> row = new HashMap<>();
			row.put("subject", e.getKey());
			row.put("rate", rate);
			row.put("mine", mine.contains(e.getKey()));
			rows.add(row);
		}
		rows.sort((a, b) -> Integer.compare((int) b.get("rate"), (int) a.get("rate")));
		return rows.size() > ELECTIVE_MAX ? new ArrayList<>(rows.subList(0, ELECTIVE_MAX)) : rows;
	}

	// 학생부: 회원 → 영역 → 항목 수
	private Map<Long, Map<String, Integer>> recordCounts(List<RecordItem> list) {
		Map<Long, Map<String, Integer>> map = new HashMap<>();
		for(RecordItem i : list) {
			String key = null;
			if("SUBJECT".equals(i.getTab())) key = "세특";
			else if("CREATIVE".equals(i.getTab()) && i.getArea() != null) {
				String a = i.getArea().replace(" ", "");
				if(a.contains("자율")) key = "자율·자치활동";
				else if(a.contains("동아리")) key = "동아리활동";
				else if(a.contains("진로")) key = "진로활동";
			}
			if(key == null) continue;
			map.computeIfAbsent(i.getMember().getMemberId(), k -> new HashMap<>()).merge(key, 1, Integer::sum);
		}
		return map;
	}

	// 과목 이름 → 과목군 (과목 코드가 비어 있는 성적이 많아서 이름 글자로 나눔)
	private static final String[] FOREIGN_LANG = {"중국어", "일본어", "독일어", "프랑스어", "스페인어", "러시아어", "아랍어", "베트남어", "한문"};
	private String groupOf(String name) {
		if(name == null) return null;
		String n = name.replace(" ", "");
		for(String k : FOREIGN_LANG) if(n.contains(k)) return null;
		if(n.contains("영어") || n.contains("영미")) return "영어";
		if(n.contains("수학") || n.contains("대수") || n.contains("미적분") || n.contains("확률") || n.contains("기하")) return "수학";
		if(n.contains("국어") || n.contains("문학") || n.contains("독서") || n.contains("화법") || n.contains("작문")
				|| n.contains("언어") || n.contains("매체") || n.contains("고전") || n.contains("문법")) return "국어";
		if(n.contains("과학") || n.contains("물리") || n.contains("화학") || n.contains("생명") || n.contains("생물") || n.contains("지구")) return "과학";
		if(n.contains("사회") || n.contains("역사") || n.contains("한국사") || n.contains("지리") || n.contains("윤리")
				|| n.contains("정치") || n.contains("경제") || n.contains("법") || n.contains("세계사") || n.contains("문화")) return "사회";
		return null;
	}

	// 승인 + 통계 동의 + 최근 3개 학년도 + 성적 있는 결과
	private List<AdmissionResult> baseList(String period, boolean jeongsi) {
		int minYear = LocalDate.now().getYear() - 1; // 2026년이면 2025~2027학년도
		List<AdmissionResult> base = new ArrayList<>();
		for(AdmissionResult r : admissionResultRepository
				.findByVerificationStatusAndAdmPeriodAndMember_StatsAgreeTrue("APPROVED", period)) {
			if(r.getYear() == null || r.getYear() < minYear) continue;
			if(gradeOf(r, jeongsi) == null) continue;
			base.add(r);
		}
		return base;
	}

	// 내 목표 학교 - goal.univ JSON: [{"univ":"건국대학교","major":"컴퓨터공학부"}, ...]
	private List<Map<String, String>> goalUnivs(Long memberId) throws Exception {
		Optional<Goal> goal = goalRepository.findById(memberId);
		if(!goal.isPresent() || goal.get().getUniv() == null) return new ArrayList<>();
		return new ObjectMapper().readValue(goal.get().getUniv(), new TypeReference<List<Map<String, String>>>() {});
	}

	// 목표 학교마다 전형별 지원 · 합격 + 합격자 분포
	private List<Map<String, Object>> targetList(List<AdmissionResult> base, List<Map<String, String>> goals, String admType, boolean jeongsi) {
		List<Map<String, Object>> targets = new ArrayList<>();
		for(Map<String, String> g : goals) {
			Map<String, int[]> types = new LinkedHashMap<>(); // 전형 → {지원, 합격}
			for(AdmissionResult r : base) {
				if(!same(r.getUnivName(), g.get("univ")) || !same(r.getMajorName(), g.get("major"))) continue;
				if(admType != null && !admType.isEmpty() && !admType.equals(r.getAdmType())) continue;
				int[] cnt = types.computeIfAbsent(r.getAdmType(), k -> new int[2]);
				cnt[0]++;
				if("PASS".equals(r.getResult())) cnt[1]++;
			}
			// 아직 결과가 하나도 없는 목표 학교도 한 줄 보냄 (화면에 "아직 결과가 없어요")
			if(types.isEmpty()) {
				Map<String, Object> t = new HashMap<>();
				t.put("univName", g.get("univ"));
				t.put("majorName", g.get("major"));
				t.put("apply", 0);
				t.put("pass", 0);
				t.put("passTotal", 0);
				targets.add(t);
				continue;
			}
			for(Map.Entry<String, int[]> e : types.entrySet()) {
				Map<String, Object> t = new HashMap<>();
				t.put("univName", g.get("univ"));
				t.put("majorName", g.get("major"));
				t.put("admType", e.getKey());
				t.put("apply", e.getValue()[0]);
				t.put("pass", e.getValue()[1]);
				putDist(t, passGrades(base, g.get("univ"), g.get("major"), e.getKey(), jeongsi));
				targets.add(t);
			}
		}
		return targets;
	}

	// 이 학과 · 전형 합격자 성적 (정렬됨)
	private List<Double> passGrades(List<AdmissionResult> base, String univ, String major, String admType, boolean jeongsi) {
		List<Double> grades = new ArrayList<>();
		for(AdmissionResult r : base) {
			if(!"PASS".equals(r.getResult())) continue;
			if(!same(r.getUnivName(), univ) || !same(r.getMajorName(), major)) continue;
			if(!Objects.equals(r.getAdmType(), admType)) continue;
			grades.add(gradeOf(r, jeongsi));
		}
		Collections.sort(grades);
		return grades;
	}

	// 합격자 수 + 최소 · 25% · 중간 · 75% · 최대
	private void putDist(Map<String, Object> map, List<Double> grades) {
		map.put("passTotal", grades.size());
		if(grades.isEmpty()) return;
		map.put("min", grades.get(0));
		map.put("max", grades.get(grades.size() - 1));
		map.put("p25", round(percentile(grades, 0.25), 2));
		map.put("p50", round(percentile(grades, 0.5), 2));
		map.put("p75", round(percentile(grades, 0.75), 2));
	}

	// 학기 성적 목록 → { "1-1": 2.1, ... }
	private Map<String, Double> semesterMap(List<SchoolScore> list) {
		Map<String, Double> map = new LinkedHashMap<>();
		for(SchoolScore s : list) {
			if(s.getAvgGrade() == null) continue;
			map.put(s.getSchoolGrade() + "-" + s.getSemester(), s.getAvgGrade().doubleValue());
		}
		return map;
	}

	// 목표 학교인지
	private boolean isGoal(List<Map<String, String>> goals, String univ, String major) {
		for(Map<String, String> g : goals) {
			if(same(g.get("univ"), univ) && same(g.get("major"), major)) return true;
		}
		return false;
	}

	// 공백 빼고 같은 글자인지 ("건국대학교" = "건국 대학교")
	private boolean same(String a, String b) {
		if(a == null || b == null) return false;
		return a.replace(" ", "").equals(b.replace(" ", ""));
	}

	// 수시면 내신, 정시면 수능 성적
	private Double gradeOf(AdmissionResult r, boolean jeongsi) {
		BigDecimal g = jeongsi ? r.getJeongsiGrade() : r.getSusiGrade();
		return g == null ? null : g.doubleValue();
	}

	// 정렬된 목록에서 q 위치 값 (0.5면 중간값)
	private double percentile(List<Double> sorted, double q) {
		double pos = (sorted.size() - 1) * q;
		int lo = (int) Math.floor(pos);
		int hi = (int) Math.ceil(pos);
		return sorted.get(lo) + (sorted.get(hi) - sorted.get(lo)) * (pos - lo);
	}

	private double round(double v, int digits) {
		double p = Math.pow(10, digits);
		return Math.round(v * p) / p;
	}

	
	// 마이페이지 목표 화면 코드 → 합격 결과에 저장
	private static final Map<String, String> TYPE_LABEL = new HashMap<>();
	private static final Map<String, String> FIELD_LABEL = new HashMap<>();
	static {
		TYPE_LABEL.put("GYOGWA", "학생부교과");
		TYPE_LABEL.put("JONGHAP", "학생부종합");
		TYPE_LABEL.put("NONSUL", "논술");

		FIELD_LABEL.put("HUMANITIES", "인문 계열");
		FIELD_LABEL.put("SOCIAL", "사회 계열");
		FIELD_LABEL.put("NATURAL", "자연 계열");
		FIELD_LABEL.put("ENGINEERING", "공학 계열");
		FIELD_LABEL.put("MEDICAL", "의약 계열");
		FIELD_LABEL.put("EDUCATION", "교육 계열");
		FIELD_LABEL.put("ARTS", "예체능 계열");
	}
	
	// 통계 화면 처음 기준 - 목표 화면의 관심 전형 · 희망 계열 첫 번째 값
	@Override
	public Map<String, Object> statsGoal(Long memberId) throws Exception {
		Map<String, Object> map = new HashMap<>();
		map.put("period", "SUSI"); // 기본 수시
		map.put("admType", ""); // 기본 전체
		map.put("track", ""); // 기본 전체
		
		Optional<Goal> goal = goalRepository.findById(memberId);
		if(!goal.isPresent()) return map; // 목표 없으면 수시, 전체, 전체
		
		ObjectMapper om = new ObjectMapper();
		TypeReference<List<String>> type = new TypeReference<List<String>>() {};
		
		// 관심 전형 - ["GYOGWA","JONGHAP"]
		if(goal.get().getTracks() != null) {
			List<String> tracks = om.readValue(goal.get().getTracks(), type);
			String first = null;
			for(String t : tracks) {
				if(TYPE_LABEL.containsKey(t)) {first = TYPE_LABEL.get(t); break;}
			}
			if(first != null) map.put("admType", first);
			// 정시만 골랐으면 정시 기준
			else if(tracks.contains("JEONGSI")) map.put("period", "JEONGSI");
		}
		
		// 희망 계열 - ["NATURAL","ENGINEERING"]
		if(goal.get().getFields() != null) {
			List<String> fields = om.readValue(goal.get().getFields(), type);
			for(String f : fields) {
				if(FIELD_LABEL.containsKey(f)) {map.put("track", FIELD_LABEL.get(f)); break;}
			}
		}
		return map;
	}
}
