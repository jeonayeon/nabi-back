package com.nabi.service.jokbo;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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
	
	
	private static final int MAX_FILES = 10;      // 한 번에 올릴 수 있는 사진 수
	private static final int DEFAULT_PRICE = 100;  // 판매가 기본값 (관리자 설정 
	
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
		Jokbo jokbo = canView(memberId, jokboId);
		
		// fileName(JSON 배열)
		// 파일명 목록 가져오기 → JSON을 List<String>으로 변환
		// objectMapper - json 변환 도구, readValue - json을 자바 객체로 변환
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
		
		List<String> names = objectMapper.readValue(jokbo.getFileName(), List.class);
		List<File> images = new ArrayList<>();
		for(String name : names) {
			File file = new File(dupload, name);
			if(!file.exists()) throw new Exception("파일 없음: " + name);
			images.add(file);
		}
		// 파일 이름 - "서울고등학교_2023_2학기_기말고사_수학.pdf"
		String fileName = (jokbo.getSchool() == null ? "" : jokbo.getSchool().getName()+"_")
				+ jokbo.getYear() + "_" + jokbo.getSemester() + "학기_"
				+ EXAM_LABEL.getOrDefault(jokbo.getExamType(), jokbo.getExamType()) +"_"
				+ jokbo.getSubject() + ".pdf";
		Map<String, Object> result = new HashMap<>();
		result.put("name", fileName);
		result.put("pdf", PdfUtil.imagesToPdf(images));
		return result;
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

		// 4. 파일 저장 - 이름은 UUID, 올린 순서 = 쪽 순서
		List<String> names = new ArrayList<>();
		try {
			for(MultipartFile f : files) {
				// 유틸이 확장자와 실제 형식이 같은지 확인했으니 확장자 그대로
				String origin = f.getOriginalFilename().toLowerCase();
				String ext = origin.endsWith(".png") ? ".png" : ".jpg";
				String name = UUID.randomUUID() + ext;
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
					.price(DEFAULT_PRICE)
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
			res = new RestTemplate().postForObject("http://localhost:8001/jokbo/recognize", body, Map.class);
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
				// 새로 추가한 문항 - 위치 없음 (관리자가 검토할 때 자름)
				item = JokboItem.builder().jokbo(jokbo).itemNo(no).itemType(type).build();
			} else {
				item = itemMap.get(itemId);
				if(item == null) continue; // 다른 족보 문항 id면 무시
			}
			item.setItemNo(no);
			item.setItemType(type);
			item.setAnswer(answer);
			// 잘못 잘림 → 위치 지우기 (관리자가 다시 자름)
	        // 쪽 · 위치 - AI가 잡은 그대로거나, 학생이 직접 잡은 것 (없으면 null)
	        item.setPageNo(it.get("page") == null ? null : ((Number) it.get("page")).intValue());
	        item.setImageRegion(it.get("region") == null ? null : new ObjectMapper().writeValueAsString(it.get("region")));
			jokboItemRepository.save(item);

			// 맞았는지 - 내 답·정답 둘 다 있으면 비교, 아니면 AI가 읽은 채점 표시
			// Boolean.valueOf - 삼항 결과를 대문자 Boolean으로 맞춰야 null이 와도 안 터짐
			Boolean isCorrect = (pick != null && answer != null)
					? Boolean.valueOf(pick.equals(answer))
					: (itemId == null ? null : prevCorrect.get(itemId));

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

		Map<String, Object> res = new RestTemplate().postForObject("http://localhost:8001/jokbo/analyze", body, Map.class);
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
}
