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
import com.nabi.repository.AdmissionResultRepository;
import com.nabi.repository.GoalRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.SchoolScoreRepository;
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
