package com.nabi.service.jokbo;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.dto.NotificationDto;
import com.nabi.entity.Jokbo;
import com.nabi.entity.JokboAnswer;
import com.nabi.entity.JokboItem;
import com.nabi.entity.JokboPurchase;
import com.nabi.entity.Member;
import com.nabi.entity.PointHistory;
import com.nabi.entity.Subject;
import com.nabi.repository.JokboAnswerRepository;
import com.nabi.repository.JokboItemRepository;
import com.nabi.repository.JokboPurchaseRepository;
import com.nabi.repository.JokboRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.PointHistoryRepository;
import com.nabi.repository.SubjectRepository;
import com.nabi.repository.jokbo.JokboQueryRepository;
import com.nabi.service.aiLog.AiLogService;
import com.nabi.service.auth.MemberService;
import com.nabi.util.FileValidationUtil;
import com.nabi.util.PageInfo;
import com.nabi.util.PdfUtil;

@Service
@Transactional(rollbackFor = Exception.class)
public class JokboServiceImpl implements JokboService {
	
	@Autowired
	private JokboItemRepository jokboItemRepository;
	@Autowired
	private JokboAnswerRepository jokboAnswerRepository;
	@Autowired
	private JokboPurchaseRepository jokboPurchaseRepository;
	@Autowired
	private JokboRepository jokboRepository;
	@Autowired
	private MemberRepository memberRepository;
	@Autowired
	private PointHistoryRepository pointHistoryRepository;
	@Autowired
	private SubjectRepository subjectRepository;
	@Autowired
	private JokboQueryRepository jokboQueryRepository;
	@Autowired
	private ObjectMapper objectMapper;
	@Autowired
	private FileValidationUtil fileValidationUtil;
	@Value("${dupload}")
	private String dupload;
	@Autowired
	private MemberService memberService;
	@Autowired
	private AiLogService aiLogService;
	@Value("${gradeAiURL}")
	private String gradeAiURL; // 파이썬 서버 주소
	
	
	// 이름 묶기 결과 저장 - 같은 이름 목록이면 AI 다시 안 부름 (서버 켜져 있는 동안 유지)
	private final Map<String, Map<String, String>> groupCache = new ConcurrentHashMap<>();
	
	private static final int MAX_FILES = 10;      // 한 번에 올릴 수 있는 사진 수
	
	// 보유 중인 족보 {list: 이번 페이지 족보들, totalCount: 전체 구매 개수
	@Override
	public Map<String, Object> ownedList(Long memberId, PageInfo pageInfo) throws Exception {
		// 1. 페이징 처리
		PageRequest pageRequest = PageRequest.of(pageInfo.getCurPage()-1, 10);
		
		Page<JokboPurchase> page;
		page = jokboPurchaseRepository.findByMember_MemberIdOrderByPurchaseAtDesc(memberId, pageRequest);
		
		// 2. 페이지 버튼 범위
		Integer allPage = page.getTotalPages();
		Integer startPage = (pageInfo.getCurPage()-1)/10*10+1;
		Integer endPage = Math.min(startPage+9, allPage);
		
		pageInfo.setAllPage(allPage);
		pageInfo.setStartPage(startPage);
		pageInfo.setEndPage(endPage);
		// 전체 구매 개수
		pageInfo.setTotalCount(page.getTotalElements());
		
		// 3. 이번 페이지 족보들
		List<Map<String, Object>> list = page
				.getContent()
				.stream()
				.map(p -> {
					Jokbo jokbo = p.getJokbo();
					Map<String, Object> one = new HashMap<>();
					one.put("jokboId", jokbo.getJokboId());
					// 제목에 씀
					one.put("year", jokbo.getYear());
					one.put("grade", jokbo.getGrade());
					one.put("semester", jokbo.getSemester());
					one.put("subject", jokbo.getSubject());
					one.put("examType", jokbo.getExamType());
					one.put("schoolName", jokbo.getSchool() == null ? null : jokbo.getSchool().getName());
					// 시험지 장수 = failName의 길이
					one.put("pageCount", pageCount(jokbo.getFileName()));
					one.put("purchaseAt", p.getPurchaseAt());
					// 답지 유무
					one.put("hasAnswerKey", jokboItemRepository.existsByJokbo_JokboIdAndAnswerIsNotNull(jokbo.getJokboId()));
					return one;
				}).collect(Collectors.toList());
		
		// 4. 목록 + 전체 개수
		Map<String, Object> result = new HashMap<>();
		result.put("list", list);
		return result;
	}

	// fileName → 장수, 비었으면 0
	private int pageCount(String fileName) {
		if(fileName == null) return 0;
		try {
			return objectMapper.readValue(fileName, List.class).size();
		} catch(Exception e) {
			e.printStackTrace();
			return 0;
		}
	}

	// 족보 구매 팝업 정보
	@Override
	public Map<String, Object> ownedInfo(Long memberId, Long jokboId) throws Exception {
		Jokbo jokbo = canView(memberId, jokboId);
		
		Map<String, Object> result = new HashMap<>();
		result.put("jokboId", jokbo.getJokboId());
		// 제목 조합
		result.put("year", jokbo.getYear());
		result.put("grade", jokbo.getGrade());
		result.put("semester", jokbo.getSemester());
		result.put("subject", jokbo.getSubject());
		result.put("examType", jokbo.getExamType());
		result.put("schoolName", jokbo.getSchool() == null ? null : jokbo.getSchool().getName());
		result.put("pageCount", pageCount(jokbo.getFileName()));
		return result;
	}

	// 족보 구매 이미지
	@Override
	public File pageFile(Long memberId, Long jokboId, Integer no) throws Exception {
		Jokbo jokbo = jokboRepository.findById(jokboId)
				.orElseThrow(() -> new Exception("족보 없음"));
		
		// fileName(JSON 배열) → 파일명 목록
		List<String> names = objectMapper.readValue(jokbo.getFileName(), List.class);
		if(no == null || no < 1 || no > names.size()) throw new Exception("없는 쪽");
		
		// 실제 파일 찾기
		File file = new File(dupload, names.get(no - 1));
		if(!file.exists()) throw new Exception("파일 없음");
		return file;
	}

	// 볼 수 있는지 권한
	private Jokbo canView(Long memberId, Long jokboId) throws Exception {
		Jokbo jokbo = jokboRepository.findById(jokboId)
				.orElseThrow(()->new Exception("족보 없음"));
		
		boolean buy = jokboPurchaseRepository.existsByMember_MemberIdAndJokbo_JokboId(memberId, jokboId);
		boolean mine = jokbo.getMember() != null && memberId.equals(jokbo.getMember().getMemberId());
		if(!buy && !mine) throw new Exception("구매하지 않은 족보");
		return jokbo;
	}

	// 시험 종류 code → 글자 (PDF 파일 이름용, 화면의 EXAM_LABEL과 같은 값)
	private static final Map<String, String> EXAM_LABEL = Map.of("MIDTERM", "중간고사", "FINAL", "기말고사");
	
	// 족보 pdf 다운
	@Override
	public Map<String, Object> downloadPdf(Long memberId, Long jokboId) throws Exception {
		Jokbo jokbo = canView(memberId, jokboId); // 산사람인지, 올린 사람인지 확인
		
		// 파일 이름 - "서울고등학교_2023_2학기_기말고사_수학.pdf"
		String fileName = (jokbo.getSchool() == null ? "" : jokbo.getSchool().getName()+"_")
				+ jokbo.getYear() + "_" + jokbo.getSemester() + "학기_"
				+ EXAM_LABEL.getOrDefault(jokbo.getExamType(), jokbo.getExamType()) +"_"
				+ jokbo.getSubject() + ".pdf";
		
		// 정답표 제목 - "서울고등학교 · 2023년 1학년 2학기 기말고사 · 수학"
		String title = (jokbo.getSchool() == null ? "" : jokbo.getSchool().getName() + "_")
				+ examLabel(jokbo) + "_" + jokbo.getSubject() + "_답지";
		
		byte[] pdf;
		try {
			pdf = makePdf(jokbo, title);
		} catch(Exception e) {
			e.printStackTrace();
			// 정답표 없이 원본만 (지금까지 쓰던 방식)
			List<String> names = objectMapper.readValue(jokbo.getFileName(), List.class);
			List<File> images = new ArrayList<>();
			for(String name : names) {
				File file = new File(dupload, name);
				if(!file.exists()) throw new Exception("파일 없음: " + name);
				images.add(file);
			}
			pdf = PdfUtil.imagesToPdf(images);
		}		

		Map<String, Object> result = new HashMap<>();
		result.put("name", fileName);
		result.put("pdf", pdf);
		return result;
	}

	// [정리본] 추가: 파이썬에 PDF 만들기 요청 - 문항 위치(쪽 · 영역)까지 보내면 파이썬이 정리본을 만들고,
	//   점검(빠진 번호 · 위치 없음 · 겹침)에 걸리면 알아서 원본 사진 그대로 만듦
	private byte[] makePdf(Jokbo jokbo, String title) throws Exception {
		Map<String, Object> body = new HashMap<>();
		body.put("title", title);
		body.put("paperTitle", paperTitle(jokbo));
		body.put("pages", pageList(jokbo));
		body.put("items", pdfItems(jokbo.getJokboId()));
		byte[] pdf = new RestTemplate().postForObject(gradeAiURL + "/jokbo/pdf", body, byte[].class);
		if(pdf == null || pdf.length == 0) throw new Exception("빈 PDF");
		return pdf;
	}

	// [정리본] 추가: 정리본 첫 장 제목 - "서울고등학교 · 2023년 1학년 2학기 기말고사 · 수학"
	private String paperTitle(Jokbo jokbo) {
		return (jokbo.getSchool() == null ? "" : jokbo.getSchool().getName() + " · ")
				+ examLabel(jokbo) + " · " + jokbo.getSubject();
	}

	// [정리본] 수정: 문항 - 번호 · 유형 · 실제 정답(학생 답은 안 보냄) + 쪽 · 영역(정리본 자를 때)
	private List<Map<String, Object>> pdfItems(Long jokboId) {
		return jokboItemRepository.findByJokbo_JokboIdOrderByItemIdAsc(jokboId)
				.stream()
				.map(item -> {
					Map<String, Object> m = new HashMap<>();
					m.put("no", item.getItemNo());
					m.put("type", item.getItemType());
					m.put("answer", item.getAnswer());
					m.put("page", item.getPageNo());
					m.put("region", regionOf(item.getImageRegion()));
					return m;
				}).collect(Collectors.toList());
	}

	// 영역 JSON 글자 → Map (없거나 깨졌으면 null → 파이썬 점검이 "위치를 못 찾았어요"로 잡음)
	@SuppressWarnings("unchecked")
	private Map<String, Object> regionOf(String json) {
		if(json == null || json.isBlank()) return null;
		try {
			return objectMapper.readValue(json, Map.class);
		} catch(Exception e) {
			return null;
		}
	}


	// 족보 목록 - 검색 조건 + 5개씩, 줄마다 내가 이미 샀는지 표시
	@Override
	public Map<String, Object> jokboList(Long memberId, boolean mySchool, String schoolName, Integer year,
			List<String> exam, List<Integer> grade, List<String> subject, PageInfo pageInfo) throws Exception {
		// 1. 로그인 회원인가?
		Member member = memberRepository.findById(memberId)
				.orElseThrow(() -> new Exception("회원 정보 없음"));
		
		// 2. 검색 + 페이징
		// 한 페이지에 보여줄 자료 개수
		// PageInfo는 1부터 시작, PageRequest는 0부터 시작 = 기준 맞추려고 1뺌
		PageRequest pageRequest = PageRequest.of(pageInfo.getCurPage()-1, 5);
		Page<Map<String, Object>> page;
		page = jokboQueryRepository.findJokboList(member, mySchool, schoolName, year, exam, grade, subject, pageRequest);
		
		// 3. 페이지 버튼 범위 + 전체 개수 - 보유 족보와 같은 방식
		Integer allPage = page.getTotalPages();
		// 현재 페이지가 속한 페이지 묶음의 첫 번째 페이지 번호를 계산 - n개씩 묶어서 보여주려고
		// 현재 - 12 → 11/10*10+1 = 11 - 시작페이지
		// 몇개씩 묶고 싶은지 - 이걸로 나누고 곱함
		Integer startPage = (pageInfo.getCurPage()-1)/5*5+1;
		// 현재 페이지 묶음에서 마지막으로 보여줄 페이지 번호를 계산
		// Math.min() - (a,b) 중 더 작은 숫자 반환
		Integer endPage = Math.min(startPage+4, allPage);
		
		pageInfo.setAllPage(allPage);
		pageInfo.setStartPage(startPage);
		pageInfo.setEndPage(endPage);
		// 전체 개수
		pageInfo.setTotalCount(page.getTotalElements());
		
		// 4. 이미 산 족보인지 - 보유중 표시용
		List<Map<String, Object>> list = page.getContent();
		for(Map<String, Object> one : list) {
			Long jokboId = (Long)one.get("jokboId");
			one.put("bought", jokboPurchaseRepository.existsByMember_MemberIdAndJokbo_JokboId(memberId, jokboId));
			// 답지 유무 - 정답이 하나라도 있으면
			one.put("hasAnswerKey", jokboItemRepository.existsByJokbo_JokboIdAndAnswerIsNotNull(jokboId));			
		}
		
		Map<String, Object> result = new HashMap<>();
		result.put("myPoint", member.getPoint());
		result.put("list", list);
		return result;
	}
	
	
	// 내가 올린 족보 보기
	@Override
	public Map<String, Object> mineList(Long memberId, PageInfo pageInfo) throws Exception {
		PageRequest pageRequest = PageRequest.of(pageInfo.getCurPage()-1, 5);
		Page<Jokbo> page = jokboRepository.findByMember_MemberIdAndStatusNotOrderByCreatedAtDesc(memberId, "DRAFT", pageRequest);
		
		Integer allPage = page.getTotalPages();
		Integer startPage = (pageInfo.getCurPage()-1)/5*5+1;
		Integer endPage = Math.min(startPage+4, allPage);
		
		pageInfo.setAllPage(allPage);
		pageInfo.setStartPage(startPage);
		pageInfo.setEndPage(endPage);
		pageInfo.setTotalCount(page.getTotalElements());
		
		// 이번 페이지 족보들
		List<Map<String, Object>> list = page
				.getContent()
				.stream()
				.map(jokbo -> {
					Map<String, Object> one = new HashMap<>();
					one.put("jokboId", jokbo.getJokboId());
					// 제목
					one.put("grade", jokbo.getGrade());
					one.put("subject", jokbo.getSubject());
					one.put("schoolName", jokbo.getSchool() == null ? null : jokbo.getSchool().getName());
					one.put("year", jokbo.getYear());
					one.put("semester", jokbo.getSemester());
					one.put("examType", jokbo.getExamType());
					one.put("createdAt", jokbo.getCreatedAt());
					one.put("pageCount", pageCount(jokbo.getFileName()));
					// 검토 - PENDING 검토 중 / APPROVED 승인 / REJECTED 반려
					one.put("status", jokbo.getStatus());
					one.put("rejectReason", jokbo.getRejectReason());
					// 받은 포인트, 판매가
					one.put("rewardPoint", jokbo.getRewardPoint());
					one.put("price", jokbo.getPrice());
					// 답지 유무 - 정답이 하나라도 있으면
					one.put("hasAnswerKey", jokboItemRepository.existsByJokbo_JokboIdAndAnswerIsNotNull(jokbo.getJokboId()));					
					return one;
				}).collect(Collectors.toList());
		Map<String, Object> result = new HashMap<>();
		result.put("list", list);
		return result;
	}
	
	// 족보 구매
	@Override
	public Map<String, Object> buyJokbo(Long memberId, Long jokboId) throws Exception {
		Member member = memberRepository.findById(memberId)
				.orElseThrow(() -> new Exception("회원 정보가 없어요"));
		Jokbo jokbo = jokboRepository.findById(jokboId)
				.orElseThrow(() -> new Exception("족보가 없어요"));
		
		// 1. 승인된 족보인지
		if(!"APPROVED".equals(jokbo.getStatus())) {
			throw new Exception("지금은 구매할 수 없는 족보예요");
		}
		// 2. 내가 올린 족보는 구매X
		if(jokbo.getMember() != null && memberId.equals(jokbo.getMember().getMemberId())) {
			throw new Exception("내가 올린 족보는 구매할 수 없어요");
		}
		// 3. 이미 산 족보
		if(jokboPurchaseRepository.existsByMember_MemberIdAndJokbo_JokboId(memberId, jokboId)) {
			throw new Exception("이미 구매한 족보예요");
		}
		// 4. 포인트 부족
		Integer price = jokbo.getPrice() == null ? 0 : jokbo.getPrice();
		Long myPoint = member.getPoint() == null ? 0L : member.getPoint();
		if(myPoint < price) {
			throw new Exception("포인트가 부족해요");
		}
		
		// 포인트 차감 - save 없이 트랜잭션 끝날 때 UPDATE
		member.setPoint(myPoint - price);
		
		// 구매 기록 저장 - 구매 당시 가격 use_point에 저장
		// 먼저 저장해야 purchaseId가 생겨서 아래 포인트 내역에 연결 가능
		JokboPurchase purchase = JokboPurchase.builder()
				.member(member)
				.jokbo(jokbo)
				.usePoint(price)
				.purchaseAt(LocalDateTime.now())
				.build();
		jokboPurchaseRepository.save(purchase);		
		
		// 포인트 사용 내역 저장 - 마이페이지 포인트 내역에 보임
		// amount는 증감 값이라 사용이면 음수
		String title = (jokbo.getSchool() == null ? "" : jokbo.getSchool().getName() + " ")
				+ jokbo.getYear() + " " + jokbo.getSemester() + "학기 "
				+ EXAM_LABEL.getOrDefault(jokbo.getExamType(), jokbo.getExamType()) + " "
				+ jokbo.getSubject();
		PointHistory history = PointHistory.builder()
				.member(member)
				.type("USE")                                    // 사용 - 팀에서 쓰는 값 확인
				.amount(-price.longValue())                     // 감소라서 음수
				.balance(member.getPoint())                     // 차감 후 잔액
				.content("족보 구매 · " + title)                // 내역 화면 문구
				.refType("JOKBO_PURCHASE")                      // 발생 기능
				.refId(purchase.getPurchaseId())                // 어떤 구매인지 (save 후라 id 있음)
				.eventKey("JOKBO_BUY_" + memberId + "_" + jokboId) // 같은 회원이 같은 족보 두 번 차감 X
				.createdAt(LocalDateTime.now())
				.build();
		pointHistoryRepository.save(history);
		
		Map<String, Object> map = new HashMap<>();
		map.put("remainPoint", member.getPoint());
		return map;
	}

	// 시험지 올리기 모달 - 내 학교 이름
	@Override
	public Map<String, Object> uploadInfo(Long memberId) throws Exception {
		Member member = memberRepository.findById(memberId)
				.orElseThrow(() -> new Exception("회원 정보가 없어요"));
		
		Map<String, Object> map = new HashMap<>();
		map.put("schoolName", member.getSchool() == null ? null : member.getSchool().getName());
		return map;		
	}

	// 시험지 올리기 - 이미지 저장 + 족보 한 줄 (검토 중)
	@Override
	public Map<String, Object> uploadJokbo(Long memberId, String subjectCode, String subject, Integer grade,
			Integer semester, String examType, Integer year, List<MultipartFile> files) throws Exception {
		Member member = memberRepository.findById(memberId)
				.orElseThrow(() -> new Exception("회원 정보가 없어요"));

		// 1. 학교 있어야 등록 가능
		if(member.getSchool() == null) {
			throw new Exception("내 학교를 먼저 등록해 주세요");
		}

		// 전에 중간에 끈 작성 중 족보가 남아 있으면 정리 (새로고침·탭 닫기로 취소 못 한 것)
		for(Jokbo old : jokboRepository.findByMember_MemberIdAndStatus(memberId, "DRAFT")) {
			deleteDraft(old);
		}		
		
		// 과목 - 코드로 과목 테이블 조회 (족보는 과목을 연관관계로 가짐)
		Subject subjectEntity = subjectRepository.findById(subjectCode)
				.orElseThrow(() -> new Exception("없는 과목이에요"));
		
		// 2. 사진 개수
		if(files == null || files.isEmpty()) {
			throw new Exception("시험지 사진을 올려 주세요");
		}
		if(files.size() > MAX_FILES) {
			throw new Exception("사진은 한 번에 " + MAX_FILES + "장까지 올릴 수 있어요");
		}

		// 3. 형식·내용 검사 - 팀원 공용 유틸 (실제 이미지인지, 확장자 일치, 해상도)
		// 하나라도 틀리면 저장 전에 거절
		try {
			for(MultipartFile f : files) {
				int pdfPages = fileValidationUtil.validateFile(f); // 이미지면 0, PDF면 페이지 수
				if(pdfPages > 0) {
					throw new IllegalArgumentException("족보는 JPG, PNG 사진만 올릴 수 있어요");
				}
			}
			fileValidationUtil.validateDuplicateFiles(files); // 같은 사진 두 번 X
		} catch(IllegalArgumentException e) {
			throw new Exception(e.getMessage()); // 유틸 문구 그대로 화면에
		}

		
		// 4. 파일 저장 - 이름은 원본이름_회원번호_날짜시간_쪽, 올린 순서 = 쪽 순서
		// 날짜시간은 초까지 - 같은 날 같은 이름(image.jpg 등)으로 또 올려도 안 겹치게
		String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
		List<String> names = new ArrayList<>();
		try {
			for(int i = 0; i < files.size(); i++) {
				MultipartFile f = files.get(i);
				String name = saveName(f, memberId, time, i + 1);
				f.transferTo(new File(dupload, name));
				names.add(name);
			}

			// 5. 족보 한 줄 - 검토 중
			Jokbo jokbo = Jokbo.builder()
					.member(member)
					.school(member.getSchool())   // 화면 값 말고 내 학교
					.year(year)
					.semester(semester)
					.examType(examType)
					.grade(grade)
					.subjectCode(subjectEntity)
					.subject(subject)
					.status("DRAFT") // 작성 중 - 마지막 '올리기'에서 PENDING으로
					.fileName(objectMapper.writeValueAsString(names)) // ["uuid1.jpg","uuid2.png"]
					.hasAnswer(false)              // 답 입력은 다음 단계(확인 화면)에서
					.hasGrading(false)
					.createdAt(LocalDateTime.now())
					.build();
			jokboRepository.save(jokbo);

			Map<String, Object> map = new HashMap<>();
			map.put("jokboId", jokbo.getJokboId()); // 다음 단계(문항 인식)에서 씀
			return map;

		} catch(Exception e) {
			// DB는 롤백되지만 이미 저장한 파일은 안 지워짐 → 직접 지우기
			for(String n : names) new File(dupload, n).delete();
			throw e;
		}
	}

	
	// 내가 올린 검토 중 족보인지 - 인식·확인은 올린 사람이 검토 전에만
	private Jokbo myDraft(Long memberId, Long jokboId) throws Exception {
		Jokbo jokbo = jokboRepository.findById(jokboId)
				.orElseThrow(() -> new Exception("족보가 없어요"));
		if(jokbo.getMember() == null || !memberId.equals(jokbo.getMember().getMemberId())) {
			throw new Exception("내가 올린 족보만 확인할 수 있어요");
		}
		
		if(!"DRAFT".equals(jokbo.getStatus())) {
			throw new Exception("검토가 끝난 족보는 고칠 수 없어요");
		}
		return jokbo;
	}
	
	// 문항 하나 → 화면용 Map
	private Map<String, Object> itemMap(JokboItem item, JokboAnswer answer, boolean needsReview, String reason) throws Exception {
		Map<String, Object> one = new HashMap<>();
		one.put("itemId", item.getItemId());
		one.put("no", item.getItemNo());
		one.put("type", item.getItemType());
		one.put("page", item.getPageNo());
		// 이미지 영역 JSON → Map 변환
		one.put("region", item.getImageRegion() == null
				? null : objectMapper.readValue(item.getImageRegion(), Map.class));
		one.put("answer", item.getAnswer()); // 정답
		one.put("pick", answer == null ? null : answer.getPick()); // 내 답
		one.put("isCorrect", answer == null ? null : answer.getIsCorrect());
		one.put("needsReview", needsReview);
		one.put("reason", reason);
		return one;
	}
	
	// 문항 인식 - 처음이면 AI, 이미 했으면 저장된 결과
	@Override
	public Map<String, Object> recognize(Long memberId, Long jokboId) throws Exception {
		Jokbo jokbo = myDraft(memberId, jokboId);
		Map<String, Object> result = new HashMap<>();
		
		// 1. 이미 인식한 족보 - 다시 부르지 않음 (AI 비용 아끼기)
		List<JokboItem> saved = jokboItemRepository.findByJokbo_JokboIdOrderByItemIdAsc(jokboId);
		
		if(!saved.isEmpty()) {
			Map<Long, JokboAnswer> ansMap = new HashMap<>();
			for(JokboAnswer a : jokboAnswerRepository.findByJokbo_JokboId(jokboId)) {
				ansMap.put(a.getItem().getItemId(), a);
			}
			
			List<Map<String, Object>> list = new ArrayList<>();
			for(JokboItem item : saved) {
				// 저장된 결과는 위치 못 잡은 문항만 확인 필요로
				list.add(itemMap(item, ansMap.get(item.getItemId()), item.getImageRegion() == null, null));
			}
			result.put("items", list);
			return result;
		}
		
		// 2. 사진들을 base64로 - 쪽 순서 = file_name 순서
		List<String> names = objectMapper.readValue(jokbo.getFileName(), List.class);
		List<Map<String, Object>> pages = new ArrayList<>();
		for(int i = 0; i < names.size(); i++) {
			File file = new  File(dupload, names.get(i));
			if(!file.exists()) throw new Exception("시험지 파일을 찾지 못했어요");
			Map<String, Object> page = new HashMap<>();
			page.put("page", i + 1);
			page.put("mediaType", names.get(i).toLowerCase().endsWith(".png") ? "image/png" : "image/jpeg");
			page.put("data", Base64.getEncoder().encodeToString(Files.readAllBytes(file.toPath())));
			pages.add(page);
		}
		
		// 3. 파이썬 인식 호출
		Map<String, Object> body = new HashMap<>();
		body.put("subject", jokbo.getSubject());
		body.put("pages", pages);
		
		Map<String, Object> res;
		
		try {
			res = aiLogService.post(memberId, "AI_RECOGNITION", gradeAiURL + "/jokbo/recognize", body);
		} catch(Exception e) {
			e.printStackTrace();
			throw new Exception("문항 인식에 실패했어요 · 잠시 후 다시 시도해 주세요");
		}
		List<Map<String, Object>> items = res == null ? null : (List<Map<String, Object>>) res.get("items");
		if(items == null || items.isEmpty()) {
			throw new Exception("시험지에서 문항을 찾지 못했어요");
		}
		
		// 4. 저장 - 문항은 jokbo_item, 학생 답·채점 표시는 jokbo_answer
		List<Map<String, Object>> list = new ArrayList<>();
		for(Map<String, Object> it : items) {
			JokboItem item = JokboItem.builder()
					.jokbo(jokbo)
					.itemNo(String.valueOf(it.get("no")))
					.itemType((String) it.get("type"))
					.pageNo(it.get("page") == null ? null : ((Number) it.get("page")).intValue())
					.imageRegion(it.get("region") == null ? null : objectMapper.writeValueAsString(it.get("region")))
					.answer(it.get("answer") == null ? null : String.valueOf(it.get("answer")))
					.build();
			jokboItemRepository.save(item);

			// 학생 답이나 채점 표시가 있을 때만 답 한 줄
			JokboAnswer ans = null;
			if(it.get("pick") != null || it.get("isCorrect") != null) {
				ans = JokboAnswer.builder()
						.jokbo(jokbo)
						.item(item)
						.pick(it.get("pick") == null ? null : String.valueOf(it.get("pick")))
						.isCorrect((Boolean) it.get("isCorrect"))
						.createdAt(LocalDateTime.now())
						.build();
				jokboAnswerRepository.save(ans);
			}

			list.add(itemMap(item, ans,
					Boolean.TRUE.equals(it.get("needsReview")),
					(String) it.get("reason")));
		}
		result.put("items", list);
		return result;
	}

	
	// 확인 저장 = 최종 등록 - 번호·유형·답 수정, 문항 빼기·추가, 잘못 잘림 반영 후 PENDING
	@Override
	public Map<String, Object> confirmItems(Long memberId, Long jokboId, List<Map<String, Object>> items)
			throws Exception {
		Jokbo jokbo = myDraft(memberId, jokboId); // 이미 등록한 족보면 여기서 막힘
		if(items == null) items = new ArrayList<>();

		// 이 족보 문항들 {itemId: 문항}
		Map<Long, JokboItem> itemMap = new HashMap<>();
		for(JokboItem item : jokboItemRepository.findByJokbo_JokboIdOrderByItemIdAsc(jokboId)) {
			itemMap.put(item.getItemId(), item);
		}

		// 원래 채점 표시 {itemId: isCorrect} - AI가 읽은 O/X 유지용
		Map<Long, Boolean> prevCorrect = new HashMap<>();
		for(JokboAnswer a : jokboAnswerRepository.findByJokbo_JokboId(jokboId)) {
			prevCorrect.put(a.getItem().getItemId(), a.getIsCorrect());
		}
		// 답은 지우고 다시 넣기
		jokboAnswerRepository.deleteByJokbo_JokboId(jokboId);

		// 1. 화면에서 뺀 문항 지우기 - 화면에 남은 기존 문항 id만 모아서 비교
		Set<Long> keep = new HashSet<>();
		for(Map<String, Object> it : items) {
			if(it.get("itemId") != null) keep.add(((Number) it.get("itemId")).longValue());
		}
		for(JokboItem item : itemMap.values()) {
			if(!keep.contains(item.getItemId())) jokboItemRepository.delete(item);
		}

		// 2. 남은 문항 고치기 + 새 문항 추가
		boolean hasAnswer = false;
		boolean hasGrading = false;
		for(Map<String, Object> it : items) {
			String no = blankToNull(it.get("no"));
			if(no == null) throw new Exception("번호가 빈 문항이 있어요");
			String type = "ESSAY".equals(it.get("type")) ? "ESSAY" : "CHOICE";
			String answer = blankToNull(it.get("answer"));
			String pick = blankToNull(it.get("pick"));

			JokboItem item;
			Long itemId = it.get("itemId") == null ? null : ((Number) it.get("itemId")).longValue();
			if(itemId == null) {
				// 새로 추가한 문항 - 위치는 학생이 잡은 값 (아래에서 넣음)
				item = JokboItem.builder().jokbo(jokbo).itemNo(no).itemType(type).build();
			} else {
				item = itemMap.get(itemId);
				if(item == null) continue; // 다른 족보 문항 id면 무시
			}
			item.setItemNo(no);
			item.setItemType(type);
			item.setAnswer(answer);

			// 쪽 · 위치 - 화면이 보낸 경우에만 바꿈 (안 보내면 AI가 잡은 위치 유지)
			if(it.containsKey("page")) {
				item.setPageNo(it.get("page") == null ? null : ((Number) it.get("page")).intValue());
			}
			if(it.containsKey("region")) {
				item.setImageRegion(it.get("region") == null ? null : objectMapper.writeValueAsString(it.get("region")));
			}
			
			jokboItemRepository.save(item);

			// 맞았는지
			// 객관식 - 번호가 같으면 맞음
			// 서술형 - 쓰는 방식이 달라도 맞을 수 있어서, 띄어쓰기 빼고 같으면 맞음
			//          다르면 시험지 채점 표시(AI가 읽은 O/X)를 따름 (표시도 없으면 모름)
			Boolean prev = itemId == null ? null : prevCorrect.get(itemId);
			Boolean isCorrect;
			if(pick == null || answer == null) {
				isCorrect = prev;
			} else if("CHOICE".equals(type)) {
				isCorrect = Boolean.valueOf(pick.equals(answer));
			} else {
				isCorrect = pick.replaceAll("\\s", "").equals(answer.replaceAll("\\s", "")) ? Boolean.TRUE : prev;
			}

			if(pick != null || isCorrect != null) {
				jokboAnswerRepository.save(JokboAnswer.builder()
						.jokbo(jokbo)
						.item(item)
						.pick(pick)
						.isCorrect(isCorrect)
						.build());
			}
			if(pick != null) hasAnswer = true;
			if(isCorrect != null) hasGrading = true;
		}

		// 족보 표시 + 최종 등록 - 이제부터 검토 대기, 수정·삭제 불가
		jokbo.setHasAnswer(hasAnswer);
		jokbo.setHasGrading(hasGrading);
		jokbo.setStatus("PENDING");
		jokbo.setCreatedAt(LocalDateTime.now()); // 올린 날 = 등록한 날
		
		
		// 관리자 전원에게 "검토할 합격 결과 생김" 알림 - 실패해도 등록은 그대로
		// 제목: 누가 · 학교 / 내용: 올린 학교 전부
		String uploader = jokbo.getMember() == null ? "학생" : jokbo.getMember().getName();
		
		for(Member admin : memberRepository.findByRole("ADMIN")) {
			try {
				NotificationDto notiDto = new NotificationDto();
				notiDto.setMemberId(admin.getMemberId());
				notiDto.setTitle("[족보 검토] 새로운 족보 등록");
				notiDto.setContent(uploader + " 학생이 "
						+ (jokbo.getSchool() == null ? "" : jokbo.getSchool().getName())
						+ " 족보를 올렸어요. 확인해주세요.");
				notiDto.setCategory("JOKBO");
				notiDto.setSentAt(LocalDateTime.now());
				notiDto.setLinkUrl("/admin/jokbo/detail?jokboId=" + jokboId); // 관리자 족보 검토 화면
				memberService.firebaseSendMessage(notiDto);
			} catch(Exception e) {
				e.printStackTrace();
			}
		}
		
		
		Map<String, Object> map = new HashMap<>();
		map.put("jokboId", jokboId);
		return map;
	}
	
	// "" / 공백 → null
	private String blankToNull(Object v) {
		if(v == null) return null;
		String s = String.valueOf(v).trim();
		return s.isEmpty() ? null : s;	
	}
	
	
	// 저장 파일 이름 - 원본이름_회원번호_날짜시간_쪽.확장자
	// 원본 이름은 한글·영문·숫자·-·_만 남김 (경로 꼬임 · 다른 폴더에 쓰기 방지)
	private String saveName(MultipartFile file, Long memberId, String time, int page) {
		String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
		int dot = original.lastIndexOf('.');
		String ext = dot >= 0 && original.substring(dot).toLowerCase().equals(".png") ? ".png" : ".jpg";
		String base = (dot > 0 ? original.substring(0, dot) : original).replaceAll("[^가-힣a-zA-Z0-9_-]", "_");
		if(base.isEmpty()) base = "page";
		if(base.length() > 50) base = base.substring(0, 50);
		return base + "_" + memberId + "_" + time + "_" + page + ext;
	}
	
	// 작성 중 족보 통째로 지우기 - 답 → 문항 → 족보 순서 (FK 때문에 자식부터), 사진 파일까지
	private void deleteDraft(Jokbo jokbo) throws Exception {
		List<String> names = objectMapper.readValue(jokbo.getFileName(), List.class);
		jokboAnswerRepository.deleteByJokbo_JokboId(jokbo.getJokboId());
		jokboItemRepository.deleteByJokbo_JokboId(jokbo.getJokboId());
		jokboRepository.delete(jokbo);
		for(String n : names) new File(dupload, n).delete();
	}
	
	
	// 작성 중 취소 - 올리기 전에 창 닫으면
	@Override
	public void cancelDraft(Long memberId, Long jokboId) throws Exception {
		Jokbo jokbo = myDraft(memberId, jokboId); // 내 것 + 작성 중일 때만 (등록한 건 삭제 불가)
		deleteDraft(jokbo);
	}

	// 경향 분석 - 승인된 족보만. 문항마다 단원·유형·서술형 주제·난이도, 틀린 답은 오답 원인
	@SuppressWarnings("unchecked")
	@Override
	public Map<String, Object> analyzeJokbo(Long jokboId) throws Exception {
		Jokbo jokbo = jokboRepository.findById(jokboId).orElseThrow(() -> new Exception("족보가 없어요"));
		if(!"APPROVED".equals(jokbo.getStatus())) throw new Exception("승인된 족보만 분석해요");

		List<JokboItem> items = jokboItemRepository.findByJokbo_JokboIdOrderByItemIdAsc(jokboId);
		if(items.isEmpty()) throw new Exception("문항이 없어요");
		Map<Long, JokboItem> itemMap = new HashMap<>();
		for(JokboItem item : items) itemMap.put(item.getItemId(), item);
		Map<Long, JokboAnswer> ansMap = new HashMap<>();
		for(JokboAnswer a : jokboAnswerRepository.findByJokbo_JokboId(jokboId)) ansMap.put(a.getItem().getItemId(), a);

		// 문항 목록 - 위치 · 학생 답 · 정답 · 채점 결과
		List<Map<String, Object>> itemList = items.stream().map(item -> {
			JokboAnswer a = ansMap.get(item.getItemId());
			Map<String, Object> m = new HashMap<>();
			m.put("itemId", item.getItemId());
			m.put("no", item.getItemNo());
			m.put("type", item.getItemType());
			m.put("page", item.getPageNo());
			m.put("region", item.getImageRegion());
			m.put("answer", item.getAnswer());
			m.put("pick", a == null ? null : a.getPick());
			m.put("isCorrect", a == null ? null : a.getIsCorrect());
			return m;
		}).collect(Collectors.toList());

		// 이미 쓰인 이름들을 같이 보내서 같은 단원·유형을 같은 이름으로 쓰게 함
		Subject subject = jokbo.getSubjectCode();
		Map<String, Object> body = new HashMap<>();
		body.put("subject", jokbo.getSubject());
		body.put("grade", jokbo.getGrade());
		body.put("semester", jokbo.getSemester());
		body.put("examType", jokbo.getExamType());
		body.put("units", jokboItemRepository.findUnitNames(subject));
		body.put("kinds", jokboItemRepository.findItemKinds(subject));
		body.put("topics", jokboItemRepository.findEssayTopics(subject));
		body.put("mistakes", jokboAnswerRepository.findMistakes(subject));
		body.put("pages", pageList(jokbo));
		body.put("items", itemList);

		Map<String, Object> res = aiLogService.post(null, "AI_JOKBO_ANALYSIS", gradeAiURL + "/jokbo/analyze", body);
		List<Map<String, Object>> results = res == null ? new ArrayList<>() : (List<Map<String, Object>>) res.get("items");

		// 다시 분석해도 덮어쓰기라 여러 번 불러도 됨
		int count = 0;
		for(Map<String, Object> r : results) {
			if(r.get("itemId") == null) continue;
			Long itemId = ((Number) r.get("itemId")).longValue();
			JokboItem item = itemMap.get(itemId);
			if(item == null) continue;
			item.setUnitName(blankToNull(r.get("unit")));
			item.setItemKind(blankToNull(r.get("kind")));
			item.setEssayTopic(blankToNull(r.get("topic")));
			item.setDifficulty(r.get("difficulty") == null ? null : ((Number) r.get("difficulty")).intValue());
			jokboItemRepository.save(item);
			
			JokboAnswer a = ansMap.get(itemId);
			if(a != null) {
				a.setMistake(blankToNull(r.get("mistake")));
				a.setMistakeDetail(blankToNull(r.get("mistakeDetail")));
				a.setMistakeFix(blankToNull(r.get("mistakeFix")));
				jokboAnswerRepository.save(a);
			}
			count++;
		}

		Map<String, Object> map = new HashMap<>();
		map.put("jokboId", jokboId);
		map.put("total", items.size());
		map.put("analyzed", count);
		return map;
	}

	// 시험지 사진 → Python에 보낼 pages (file_name 순서 = 쪽 번호)
	private List<Map<String, Object>> pageList(Jokbo jokbo) throws Exception {
		List<String> files = new ObjectMapper().readValue(jokbo.getFileName(), new TypeReference<List<String>>() {});
		List<Map<String, Object>> pages = new ArrayList<>();
		for(int i = 0; i < files.size(); i++) {
			String name = files.get(i);
			byte[] bytes = Files.readAllBytes(Paths.get(dupload, name));
			Map<String, Object> page = new HashMap<>();
			page.put("page", i + 1);
			page.put("mediaType", name.toLowerCase().endsWith(".png") ? "image/png" : "image/jpeg");
			page.put("data", Base64.getEncoder().encodeToString(bytes));
			pages.add(page);
		}
		return pages;
	}

	// 출제 · 오답 경향 - 우리 학교 · 고른 과목의 승인된 족보만 (학년 · 시험은 선택)
	// exam: "2-FINAL" 처럼 "학기-종류" (족보 목록 필터와 같은 모양), null이면 전체 시험
	@Override
	public Map<String, Object> trend(Long memberId, String subjectCode, Integer grade, String exam) throws Exception {
		Member member = memberRepository.findById(memberId)
				.orElseThrow(() -> new Exception("회원 정보가 없어요"));
		if(member.getSchool() == null) throw new Exception("내 학교를 먼저 등록해 주세요");
		Subject subject = subjectRepository.findById(subjectCode)
				.orElseThrow(() -> new Exception("없는 과목이에요"));

		// 시험 고름 - "2-FINAL" → 2학기 · FINAL
		Integer semester = null;
		String examType = null;
		if(exam != null && exam.contains("-")) {
			String[] p = exam.split("-");
			semester = Integer.valueOf(p[0]);
			examType = p[1];
		}

		Long schoolId = member.getSchool().getSchoolId();
		List<JokboItem> allItems = jokboQueryRepository.findTrendItems(schoolId, subject, grade, semester, examType);
		// 오답률은 채점된 답만 (쿼리에서 거름)
		List<JokboAnswer> answers = jokboQueryRepository.findTrendAnswers(schoolId, subject, grade, semester, examType);

		// 같은 시험을 여러 명이 올리면 문항 겹쳐서 비율 부풀려짐
		// → 단원 · 유형 · 주제 · 문항 수는 시험마다 문항이 제일 많은 족보 하나만
		Map<Long, List<JokboItem>> byjokbo = allItems
				.stream()
				.collect(Collectors.groupingBy(i -> i.getJokbo().getJokboId()));
		Map<String, Long> bestJokbo = new HashMap<>();
		for(Map.Entry<Long, List<JokboItem>> e : byjokbo.entrySet()) {
			String key = examKey(e.getValue().get(0).getJokbo());
			Long best = bestJokbo.get(key);
			if(best == null || byjokbo.get(best).size() < e.getValue().size()) bestJokbo.put(key, e.getKey());
		}
		List<JokboItem> items = bestJokbo.values()
				.stream()
				.flatMap(id -> byjokbo.get(id).stream())
				.collect(Collectors.toList());

		// 시험 순서 - 오래된 것부터 (그래프 · 표가 왼쪽 → 오른쪽으로 시간 순)
		List<Jokbo> examJokbos = bestJokbo.values()
				.stream()
				.map(id -> byjokbo.get(id).get(0).getJokbo())
				.sorted(Comparator.comparing(Jokbo::getYear)
						.thenComparing(Jokbo::getSemester)
						.thenComparing(j -> "FINAL".equals(j.getExamType()) ? 1 : 0)
						.thenComparing(Jokbo::getGrade))
				.collect(Collectors.toList());

		// 같은 뜻 이름 묶기 - 단원 · 유형 (분석은 AI가 자유롭게 이름을 붙여서 갈라질 수 있음)
		String subjectName = allItems.isEmpty() ? subjectCode : allItems.get(0).getJokbo().getSubject();
		Map<String, String> unitGroup = groupNames(subjectName, "단원",
				items.stream().map(JokboItem::getUnitName).collect(Collectors.toList()));
		List<String> kindNames = new ArrayList<>();
		items.forEach(i -> kindNames.add(i.getItemKind()));
		answers.forEach(a -> kindNames.add(a.getItem().getItemKind()));
		Map<String, String> kindGroup = groupNames(subjectName, "유형", kindNames);

		// ===== 출제 경향 =====

		// 1. 시험별 문항 수 (오래된 것부터)
		List<Map<String, Object>> exams = examJokbos.stream().map(j -> {
			List<JokboItem> list = byjokbo.get(j.getJokboId());
			long essay = list.stream().filter(i -> "ESSAY".equals(i.getItemType())).count();
			Map<String, Object> m = new HashMap<>();
			m.put("jokboId", j.getJokboId());
			m.put("label", examLabel(j));     // 2026년 1학년 1학기 중간고사
			m.put("short", examShort(j));     // 2026 1학기 중간 - 표 · 그래프 머리용
			m.put("total", list.size());
			m.put("choice", list.size() - essay);
			m.put("essay", essay);
			return m;
		}).collect(Collectors.toList());

		// 2. 단원별 출제 비율 + 시험마다 몇 문제 (그래프 · 표)
		List<String> unitNames = items.stream()
				.map(JokboItem::getUnitName).filter(Objects::nonNull)
				.map(n -> unitGroup.getOrDefault(n, n))
				.collect(Collectors.toList());
		List<Map<String, Object>> units = countList(unitNames, 0);
		for(Map<String, Object> u : units) {
			String name = (String) u.get("name");
			u.put("rate", Math.round(((Long) u.get("count")) * 100.0 / unitNames.size()));
			// exams 순서대로 그 시험에 이 단원이 몇 문제였는지
			u.put("counts", examJokbos.stream()
					.map(j -> byjokbo.get(j.getJokboId()).stream()
							.filter(i -> i.getUnitName() != null && name.equals(unitGroup.getOrDefault(i.getUnitName(), i.getUnitName())))
							.count())
					.collect(Collectors.toList()));
		}

		// 3. 자주 나오는 유형 (상위 6개 + 비율)
		List<String> kindList = items.stream().map(JokboItem::getItemKind).filter(Objects::nonNull)
				.map(n -> kindGroup.getOrDefault(n, n)).collect(Collectors.toList());
		List<Map<String, Object>> kinds = countList(kindList, 6);
		for(Map<String, Object> k : kinds) k.put("rate", Math.round(((Long) k.get("count")) * 100.0 / kindList.size()));

		// 4. 서술형 단골 주제 (상위 6개 + 비율 + 나온 시험) - 같은 개념은 AI로 묶어서 셈
		List<JokboItem> essayItems = items.stream()
				.filter(i -> "ESSAY".equals(i.getItemType()) && i.getEssayTopic() != null)
				.collect(Collectors.toList());
		Map<String, String> topicGroup = groupNames(subjectName, "서술형 주제",
				essayItems.stream().map(JokboItem::getEssayTopic).collect(Collectors.toList()));
		Map<String, List<JokboItem>> byTopic = essayItems.stream()
				.collect(Collectors.groupingBy(i -> topicGroup.getOrDefault(i.getEssayTopic(), i.getEssayTopic())));
		List<Map<String, Object>> topics = byTopic.entrySet().stream().map(e -> {
			Map<String, Object> m = new HashMap<>();
			m.put("name", e.getKey());
			m.put("count", e.getValue().size());
			m.put("rate", Math.round(e.getValue().size() * 100.0 / essayItems.size()));
			m.put("exams", e.getValue().stream().map(i -> examLabel(i.getJokbo())).distinct().collect(Collectors.toList()));
			return m;
		}).sorted(Comparator.comparing((Map<String, Object> m) -> (Integer) m.get("count")).reversed())
		  .limit(6).collect(Collectors.toList());

		// 5. 위쪽 요약 칸
		long essayTotal = items.stream().filter(i -> "ESSAY".equals(i.getItemType())).count();
		// 난이도 높은 문항 번호 - 번호별 평균 난이도가 전체 평균보다 높은 번호 중 높은 순 2개 (숫자 번호만)
		//   AI가 난이도를 짜게 줘서 3.5 같은 고정 기준은 못 넘을 때가 많음 → 이 시험들 안에서 상대적으로 고름
		List<JokboItem> leveled = items.stream()
				.filter(i -> i.getDifficulty() != null && i.getItemNo().matches("\\d+"))
				.collect(Collectors.toList());
		double avgAll = leveled.stream().mapToInt(JokboItem::getDifficulty).average().orElse(0);
		Map<String, Double> avgByNo = leveled.stream()
				.collect(Collectors.groupingBy(JokboItem::getItemNo, Collectors.averagingInt(JokboItem::getDifficulty)));
		List<String> hardNos = avgByNo.entrySet().stream()
				.filter(e -> e.getValue() > avgAll)                                // 평균보다 어려운 번호만
				.sorted(Map.Entry.<String, Double>comparingByValue().reversed())   // 어려운 순
				.limit(2)
				.map(Map.Entry::getKey)
				.sorted(Comparator.comparing(Integer::valueOf))                    // 화면엔 번호 순 (9 · 12번)
				.collect(Collectors.toList());

		Map<String, Object> summary = new HashMap<>();
		summary.put("examCount", examJokbos.size());
		summary.put("pageCount", examJokbos.stream().mapToInt(j -> pageCount(j.getFileName())).sum());
		summary.put("choiceRate", items.isEmpty() ? 0 : Math.round((items.size() - essayTotal) * 100.0 / items.size()));
		summary.put("essayMin", exams.stream().mapToLong(m -> (Long) m.get("essay")).min().orElse(0));
		summary.put("essayMax", exams.stream().mapToLong(m -> (Long) m.get("essay")).max().orElse(0));
		summary.put("topUnit", units.isEmpty() ? null : units.get(0).get("name"));
		summary.put("topUnitRate", units.isEmpty() ? null : units.get(0).get("rate"));
		summary.put("hardNos", hardNos);

		// ===== 오답 경향 =====

		// 6. 취약 유형 - 유형별 오답률 + 가장 흔한 틀린 이유
		//    답이 1개뿐인 유형은 1명만 틀려도 100%라서 빼고 (2개 이상인 게 하나도 없으면 다 씀)
		Map<String, List<JokboAnswer>> byKind = answers.stream()
				.filter(a -> a.getItem().getItemKind() != null)
				.collect(Collectors.groupingBy(a -> kindGroup.getOrDefault(a.getItem().getItemKind(), a.getItem().getItemKind())));
		List<Map<String, Object>> weakAll = byKind.entrySet().stream().map(e -> {
			long wrong = e.getValue().stream().filter(a -> Boolean.FALSE.equals(a.getIsCorrect())).count();
			Map<String, Object> m = new HashMap<>();
			m.put("name", e.getKey());
			m.put("total", e.getValue().size());
			m.put("wrong", wrong);
			m.put("rate", Math.round(wrong * 100.0 / e.getValue().size()));
			m.put("why", topDetail(e.getValue()));
			return m;
		}).filter(m -> (Long) m.get("rate") > 0)
		  .collect(Collectors.toList());
		List<Map<String, Object>> weakEnough = weakAll.stream()
				.filter(m -> (Integer) m.get("total") >= 2)
				.collect(Collectors.toList());
		List<Map<String, Object>> weak = (weakEnough.isEmpty() ? weakAll : weakEnough).stream()
				.sorted(Comparator.comparing((Map<String, Object> m) -> (Long) m.get("rate"))
						.thenComparing(m -> (Integer) m.get("total")).reversed())   // 오답률 같으면 답 많은 쪽 먼저
				.limit(5).collect(Collectors.toList());

		// 7. 오답률 높은 문항 - 시험 · 번호별, 가장 많이 고른 오답 · 그 비율 · 구체적 틀린 이유
		//    틀린 사람 수 많은 순 → 같으면 오답률 순 (1명 중 1명 = 100%가 위로 오지 않게)
		Map<String, List<JokboAnswer>> byItem = answers.stream()
				.collect(Collectors.groupingBy(a -> examKey(a.getJokbo()) + "|" + a.getItem().getItemNo()));
		List<Map<String, Object>> wrongItems = byItem.values().stream().map(list -> {
			JokboAnswer first = list.get(0);
			long wrong = list.stream().filter(a -> Boolean.FALSE.equals(a.getIsCorrect())).count();
			List<Map<String, Object>> picks = countList(list.stream()
					.filter(a -> Boolean.FALSE.equals(a.getIsCorrect()) && a.getPick() != null)
					.map(JokboAnswer::getPick).collect(Collectors.toList()), 1);
			Map<String, Object> m = new HashMap<>();
			m.put("exam", examShort(first.getJokbo()));
			m.put("no", first.getItem().getItemNo());
			m.put("type", first.getItem().getItemType());
			m.put("kind", first.getItem().getItemKind() == null ? null
					: kindGroup.getOrDefault(first.getItem().getItemKind(), first.getItem().getItemKind()));
			m.put("total", list.size());
			m.put("wrong", wrong);
			m.put("rate", Math.round(wrong * 100.0 / list.size()));
			m.put("topPick", picks.isEmpty() ? null : picks.get(0).get("name"));
			m.put("topPickRate", picks.isEmpty() ? null : Math.round(((Long) picks.get(0).get("count")) * 100.0 / list.size()));
			m.put("why", topDetail(list));
			return m;
		}).filter(m -> (Long) m.get("wrong") > 0)
		  .sorted(Comparator.comparing((Map<String, Object> m) -> (Long) m.get("wrong"))
				  .thenComparing(m -> (Long) m.get("rate")).reversed())
		  .limit(5).collect(Collectors.toList());

		// 8. 자주 하는 실수 - 원인별 횟수 + 그 실수가 많이 나온 유형 2개
		Map<String, List<JokboAnswer>> byMistake = answers.stream()
				.filter(a -> a.getMistake() != null)
				.collect(Collectors.groupingBy(JokboAnswer::getMistake));
		List<Map<String, Object>> mistakes = byMistake.entrySet().stream().map(e -> {
			Map<String, Object> m = new HashMap<>();
			m.put("name", e.getKey());
			m.put("count", e.getValue().size());
			m.put("kinds", countList(e.getValue().stream()
					.map(a -> a.getItem().getItemKind()).filter(Objects::nonNull)
					.map(n -> kindGroup.getOrDefault(n, n)).collect(Collectors.toList()), 2)
					.stream().map(k -> k.get("name")).collect(Collectors.toList()));	
			// 이 실수로 틀린 문항들에서 AI가 쓴 구체적인 고치는 법 (최대 2개)
			m.put("fixes", countList(e.getValue().stream()
					.map(JokboAnswer::getMistakeFix).filter(Objects::nonNull)
					.collect(Collectors.toList()), 2)
					.stream().map(f -> f.get("name")).collect(Collectors.toList()));
			return m;
		}).sorted(Comparator.comparing((Map<String, Object> m) -> (Integer) m.get("count")).reversed())
		  .limit(3).collect(Collectors.toList());

		// 오답 경향 요약 - 채점된 답이 있는 시험지 수 · 올린 학생 수
		Map<String, Object> wrongSummary = new HashMap<>();
		wrongSummary.put("paperCount", answers.stream().map(a -> a.getJokbo().getJokboId()).distinct().count());
		wrongSummary.put("studentCount", answers.stream()
				.map(a -> a.getJokbo().getMember() == null ? null : a.getJokbo().getMember().getMemberId())
				.filter(Objects::nonNull).distinct().count());
		wrongSummary.put("answerCount", answers.size());

		Map<String, Object> map = new HashMap<>();
		map.put("schoolName", member.getSchool().getName());
		map.put("summary", summary);
		map.put("exams", exams);
		map.put("units", units);
		map.put("kinds", kinds);
		map.put("topics", topics);
		map.put("wrongSummary", wrongSummary);
		map.put("weak", weak);
		map.put("wrongItems", wrongItems);
		map.put("mistakes", mistakes);
		return map;
	}

	// 답 묶음에서 가장 많은 오답 원인 (없으면 null)
	private String topMistake(List<JokboAnswer> list) {
		List<Map<String, Object>> top = countList(list.stream()
				.filter(a -> Boolean.FALSE.equals(a.getIsCorrect()) && a.getMistake() != null)
				.map(JokboAnswer::getMistake).collect(Collectors.toList()), 1);
		return top.isEmpty() ? null : (String) top.get(0).get("name");
	}

	// 가장 흔한 구체적인 틀린 이유 - 없으면 분류 이름(계산 실수 등)으로
	private String topDetail(List<JokboAnswer> list) {
		List<Map<String, Object>> top = countList(list.stream()
				.filter(a -> Boolean.FALSE.equals(a.getIsCorrect()) && a.getMistakeDetail() != null)
				.map(JokboAnswer::getMistakeDetail).collect(Collectors.toList()), 1);
		return top.isEmpty() ? topMistake(list) : (String) top.get(0).get("name");
	}
	
	// 짧은 시험 이름 - 예: 2026 1학기 중간 (표 · 그래프 머리용)
	private String examShort(Jokbo jokbo) {
		return jokbo.getYear() + " " + jokbo.getSemester() + "학기 "
				+ ("MIDTERM".equals(jokbo.getExamType()) ? "중간" : "기말");
	}

	// 같은 시험 묶는 키 - 연도, 학기, 시험, 학년
	private String examKey(Jokbo jokbo) {
		return jokbo.getYear() + "-" + jokbo.getSemester()
			+ "-" + jokbo.getExamType() + "-" + jokbo.getGrade();
	}
	
	// 화면용 시험 이름 - 예: 2026년 1학년 1학기 중간고사
	private String examLabel(Jokbo jokbo) {
		return jokbo.getYear() + "년 " + jokbo.getGrade() + "학년 " + jokbo.getSemester()
			+ "학기 " + EXAM_LABEL.getOrDefault(jokbo.getExamType(), jokbo.getExamType());
	}
	
	// 이름 목록 → [{name, count}] 많은 순 (limit 0이면 전부)
	private List<Map<String, Object>> countList(List<String> names, Integer limit) {
		return names.stream()
					.collect(Collectors.groupingBy(n -> n, Collectors.counting()))
					.entrySet().stream()
					.sorted(Map.Entry.<String, Long>comparingByValue().reversed())
					.limit(limit > 0 ? limit : Long.MAX_VALUE)
					.map(e -> {
						Map<String, Object> map = new HashMap<>();
						map.put("name", e.getKey());
						map.put("count", e.getValue());
						return map;
					}).collect(Collectors.toList());
	}

	// 족보 답지 이미지 - 실제 정답만 (학생 답 X), 산 사람 · 올린 사람만
	@Override
	public byte[] answerImage(Long memberId, Long jokboId) throws Exception {
		Jokbo jokbo = canView(memberId, jokboId);

		// 정답표 제목 - PDF와 같게
		String title = (jokbo.getSchool() == null ? "" : jokbo.getSchool().getName() + " · ")
				+ examLabel(jokbo) + " · " + jokbo.getSubject();

		// 문항 - 번호 · 유형 · 실제 정답 (번호 순서는 Python이 맞춤)
		List<Map<String, Object>> itemList = jokboItemRepository.findByJokbo_JokboIdOrderByItemIdAsc(jokboId)
				.stream()
				.map(item -> {
					Map<String, Object> m = new HashMap<>();
					m.put("no", item.getItemNo());
					m.put("type", item.getItemType());
					m.put("answer", item.getAnswer());
					return m;
				}).collect(Collectors.toList());

		Map<String, Object> body = new HashMap<>();
		body.put("title", title);
		body.put("items", itemList);
		try {
			return new RestTemplate().postForObject(gradeAiURL + "/jokbo/answer-image", body, byte[].class);
		} catch(HttpClientErrorException.NotFound e) {
			throw new Exception("답지가 없는 족보예요");      // 정답이 하나도 없을 때
		} catch(Exception e) {
			e.printStackTrace();
			throw new Exception("답지를 불러오지 못했어요");
		}
	}
	
	// 같은 뜻 이름 묶기 - {원래 이름: 대표 이름}
	// kind: "단원" / "유형", 목록이 전과 같으면 저장해 둔 결과, AI가 실패하면 원래 이름 그대로
	@SuppressWarnings("unchecked")
	private Map<String, String> groupNames(String subject, String kind, Collection<String> names) {
		List<String> sorted = names.stream().filter(Objects::nonNull).distinct().sorted().collect(Collectors.toList());
		String key = subject + "|" + kind + "|" + String.join("\u0001", sorted);
		Map<String, String> cached = groupCache.get(key);
		if(cached != null) return cached;

		Map<String, String> groups = new HashMap<>();
		for(String n : sorted) groups.put(n, n);   // 기본값 - 자기 자신
		if(sorted.size() <= 1) return groups;        // 하나뿐이면 묶을 게 없음

		try {
			Map<String, Object> body = new HashMap<>();
			body.put("subject", subject);
			body.put("kind", kind);
			body.put("names", sorted);
			Map<String, Object> res = aiLogService.post(null, "AI_JOKBO_ANALYSIS", gradeAiURL + "/jokbo/group-names", body);
			if(res != null && res.get("groups") instanceof Map) {
				for(Map.Entry<String, Object> e : ((Map<String, Object>) res.get("groups")).entrySet()) {
					if(e.getValue() != null) groups.put(e.getKey(), String.valueOf(e.getValue()));
				}
			}
		} catch(Exception e) {
			e.printStackTrace();
			return groups;   // 실패는 저장 안 함 - 다음에 다시 시도
		}
		groupCache.put(key, groups);
		return groups;
	}

	// 승인됐는데 아직 분석 안 된 족보 번호들 - 자동 분석(JokboAutoAnalyzer)이 씀
	// "분석 안 됨" = 문항은 있는데 단원 이름이 하나도 안 붙은 족보
	@Override
	public List<Long> unanalyzedIds() throws Exception {
		List<Long> ids = new ArrayList<>();
		for(Jokbo jokbo : jokboRepository.findByStatus("APPROVED")) {
			List<JokboItem> items = jokboItemRepository.findByJokbo_JokboIdOrderByItemIdAsc(jokbo.getJokboId());
			// 문항이 없으면 분석할 게 없음 (매번 실패 반복 방지)		
			if(items.isEmpty()) continue;
			boolean analyzed = false;
			for(JokboItem item : items) {
				// 하나라도 단원이 있으면 분석된 것
				if(item.getUnitName() != null) {
					analyzed = true;
					break;
				}
			}
			// 문항을 다 본 뒤에 한 번만 판단
			if(!analyzed) ids.add(jokbo.getJokboId());
		}
		return ids;
	}
}