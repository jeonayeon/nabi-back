package com.nabi.service.consult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.dto.ConsultMessageDto;
import com.nabi.entity.Consult;
import com.nabi.entity.ConsultMessage;
import com.nabi.entity.ConsultSummary;
import com.nabi.entity.School;
import com.nabi.repository.ConsultMessageRepository;
import com.nabi.repository.ConsultRepository;
import com.nabi.repository.ConsultSummaryRepository;
import com.nabi.service.aiLog.AiLogService;


@Service
@Transactional(rollbackFor = Exception.class)
public class ConsultChatServiceImpl implements ConsultChatService {

	@Autowired
	private ConsultRepository consultRepository;
	@Autowired
	private ConsultMessageRepository consultMessageRepository;
	@Autowired
	private ConsultSummaryRepository consultSummaryRepository;
	@Autowired
	private ObjectMapper objectMapper;
	@Autowired
	private AiLogService aiLogService;
	@Autowired
	private ConsultCreditService consultCreditService; // [입시 크레딧] 추가
	@Value("${gradeAiURL}")
	private String gradeAiURL;
	
	
//	1. 로그인한 학생의 상담이 맞는지 확인
//	2. 이미 AI 상담 답변이 저장되어 있는지 확인
//	3. 상담을 만들 당시 저장해 둔 성적·학생부·목표 대학 자료 가져오기
//	4. Python AI 서버에 보내기 좋은 형태로 데이터 정리
//	5. Python 서버에 자료를 보내 Claude AI 상담 결과 받기
//	6. AI가 만든 답변과 대학 추천 표를 DB에 저장
//	7. 프론트엔드에 상담 결과 전달
	
	// 첫 상담 답변 만들기
	@Override
	public Map<String, Object> makeReport(Long memberId, Long consultId) throws Exception {
		// 1. 내 상담인지
		Consult consult = consultRepository.findByConsultIdAndMember_MemberId(consultId, memberId)
				.orElseThrow(() -> new Exception("상담 없음"));
		
		// 2. 이미 AI 답변 있으면 저장된거 그대로
		// 이 상담에 role이 ASSISTANT인 메시지가 이미 있는지 확인
	    // ASSISTANT = AI가 작성한 답변
		if(consultMessageRepository.existsByConsult_ConsultIdAndRole(consultId, "ASSISTANT")) {
			ConsultMessage message = consultMessageRepository
					// 이미 답변 있으면 가장 먼저 저장된 AI 답변 가져오기
					.findFirstByConsult_ConsultIdAndRoleOrderByTurnNoAsc(consultId, "ASSISTANT")
					.orElseThrow(() -> new Exception("답변 없음"));
			
			// 프론트에 돌려줄 결과 담을 map 생성
			Map<String, Object> result = new HashMap<>();
			// 저장된 AI 답변 내용을 answer라는 이름으로 담기
			result.put("answer", message.getContent());
			// DB에 저장된 표 데이터는 JSON → 다시 List 형태로 변환해서 담음
			// 표 데이터 없으면 빈 리스트
			result.put("tables", message.getTableData() == null
					? new ArrayList<>()
					: objectMapper.readValue(message.getTableData(), List.class));
			// 제목
			result.put("title", consult.getTitle());
			// 이미 만들어진 답변 있음 → 파이썬 서버 다시 호출하지 않고 반환
			return result;	
		}
		
		// 3. Python에 보낼 학생 자료 - 스냅샷에서 꺼내 정리 (sendChat과 같은 함수를 씀)
		// {type, tracks, naesin, naesinAvg, mocks, record, target}
		Map<String, Object> pyBody = studentBody(consult);

		// 4. 학생이 처음 작성한 질문 - 없으면 빈 글자
		String question = consultMessageRepository
				.findFirstByConsult_ConsultIdAndRoleOrderByTurnNoAsc(consultId, "USER")
				// [처음 질문] 수정: 처음 질문 없이 시작한 상담이면 첫 USER가 2턴 채팅이라, 그게 맨 위 질문으로 또 나오던 것 → 1턴만
				.filter(msg -> msg.getTurnNo() != null && msg.getTurnNo() == 1)
				.map(msg -> msg.getContent())
				.orElse("");
		pyBody.put("question", question);		
		
		// 5. 파이썬 호출, 상담 요청 보내기
		// RestTemplate을 사용해 파이썬 서버에 POST 요청
		// pyBody : 파이썬으로 전달할 학생 자료
		// Map.class : 파이썬 응답을 Map 형태로 받는다는 의미
		// [입시 크레딧] 추가: 상담 시작 금액 선차감 → 답 저장까지 되면 확정, 중간에 실패하면 돌려줌
		String creditKey = consultCreditService.reserve(memberId, ConsultCreditService.START, String.valueOf(consultId));
		Map<String, Object> py;
		try {
			py = aiLogService.post(memberId, "AI_ADMISSION", gradeAiURL + "/consult/report", pyBody);
			if(py == null || py.get("error") != null || py.get("answer") == null) {
				throw new Exception("상담 답변 실패 " + (py == null ? "응답 없음" : py.get("error")));
			}
			
			// 6. AI 답변 저장 - 내용은 content, 표는 table_data(JSON)
			consultMessageRepository.save(ConsultMessageDto.builder()
					.consultId(consultId) // 어떤 상담에 속한 답변인지 저장
					.role("ASSISTANT") // AI가 작성한 메시지
					.turnNo(1) // 첫 AI 답변 - 질문+답변이 한 쌍
					.content(py.get("answer").toString()) // AI가 작성한 상담 글
					// AI가 작성한 표, java 객체를 JSON 문자열로 바꿔서 저장
					.tableData(objectMapper.writeValueAsString(py.get("tables"))) 
					.build().toEntity()); // DTO를 Entity로 변환한 뒤 DB에 저장
		} catch(Exception e) {
			consultCreditService.refund(memberId, creditKey);
			throw e;
		}
		consultCreditService.complete(memberId, creditKey);
		
		// 6-1. 제목을 ai 요약으로 넣기
		Object aiTitle = py.get("title");
		if(aiTitle != null && !aiTitle.toString().isBlank()) {
			consult.setTitle(aiTitle.toString());
		}
		
		// 7. 프론트에 상담 결과 반환
		Map<String, Object> result = new HashMap<>();
		// 상담 답변 글
		result.put("answer", py.get("answer"));
		// 전형별 대학 추천 표
		result.put("tables", py.get("tables"));
		// ai 제목
		result.put("title", consult.getTitle());
		return result;
	}

	// 상담 상세 - 스냅샷 가져오기
	@Override
	public Map<String, Object> getDetail(Long memberId, Long consultId) throws Exception {
		// 1. 내 상담인가?
		Consult consult = consultRepository.findByConsultIdAndMember_MemberId(consultId, memberId)
				.orElseThrow(() -> new Exception("상담 없음"));
		ConsultSummary summary = consultSummaryRepository.findById(consultId)
				.orElseThrow(() -> new Exception("상담 스냅샷 없음"));
		
		// 2. 스냅샷 글자(JSON) → Map, List
		Map<String, Object> base = objectMapper.readValue(summary.getBaseScore(), Map.class);
		List<Map<String, Object>> records = objectMapper.readValue(summary.getRecordSnapshot(), List.class);
		Map<String, Object> result = new HashMap<>();
		
		// 3. 수시/정시, 전형
		result.put("type", consult.getType());
		result.put("tracks", objectMapper.readValue(consult.getTracks(), List.class));
		// 4. 내신 평균
		result.put("naesinAvg", base.get("naesinAvg"));
		// 5. 목표 줄
		result.put("target", objectMapper.readValue(summary.getTargetSnapshot(), Map.class));
		// 6. 내 질문
		result.put("question", consultMessageRepository
				.findFirstByConsult_ConsultIdAndRoleOrderByTurnNoAsc(consultId, "USER")
				// [처음 질문] 수정: 처음 질문 없이 시작한 상담이면 첫 USER가 2턴 채팅이라, 그게 맨 위 질문으로 또 나오던 것 → 1턴만
				.filter(msg -> msg.getTurnNo() != null && msg.getTurnNo() == 1)
				.map(msg -> msg.getContent())
				.orElse(""));
		// 제목
		result.put("title", consult.getTitle());
		
		// 고교 유형 - 상단 정보 줄에 표시 (학교 없으면 null)
		School school = consult.getMember().getSchool();
		result.put("schoolType", school == null ? null : school.getSchoolType());		
		
		
		// 7. 이어지는 대화 - 1턴은 question + report 따로 그림
		List<Map<String, Object>> messages = new ArrayList<>();
		for(ConsultMessage m : consultMessageRepository.findByConsult_ConsultIdOrderByTurnNoAscMessageIdAsc(consultId)) {
			if(m.getTurnNo() <= 1) continue;
			Map<String, Object> one = new HashMap<>();
			one.put("turnNo", m.getTurnNo());
			one.put("role", m.getRole());
			one.put("content", m.getContent());
			// 표는 글자(JSON) → 배열, 없으면 빈 배열
			one.put("tables", m.getTableData() == null ? new ArrayList<>()
					: objectMapper.readValue(m.getTableData(), List.class));
			messages.add(one);
		}
		result.put("messages", messages);

		// 8. 끝나면 끝난 시간 + 요약
		result.put("endedAt", consult.getEndedAt());
		result.put("summary", summaryMap(summary));
		
		return result;
	}

	// 상담 목록 - 날짜, 전형, 제목
	@Override
	public List<Map<String, Object>> getList(Long memberId, String type) throws Exception {
		// 수시/정시/전체
		List<Consult> list = ("SUSI".equals(type) || "JEONGSI".equals(type))
				? consultRepository.findByMember_MemberIdAndTypeOrderByCreatedAtDesc(memberId, type)
				: consultRepository.findByMember_MemberIdOrderByCreatedAtDesc(memberId);
		
		return list.stream()
				.map(l -> {
					Map<String, Object> one = new HashMap<>();
					one.put("consultId", l.getConsultId());
					one.put("createdAt", l.getCreatedAt());
					one.put("title", l.getTitle());
					one.put("type", l.getType());
					one.put("endedAt", l.getEndedAt()); // 끝난 상담은 날짜, 아니면 null
					return one;
				}).collect(Collectors.toList());
	}
	
	
	// 이어지는 대화
	@Override
	public Map<String, Object> sendChat(Long memberId, Long consultId, String question) throws Exception {
		// 1. 확인 - 내 상담, 질문 있음, 첫답변 있음
		Consult consult = consultRepository.findByConsultIdAndMember_MemberId(consultId, memberId)
				.orElseThrow(() -> new Exception("상담 없음"));
		if(consult.getEndedAt() != null) throw new Exception("끝난 상담");
		if(question == null || question.trim().isEmpty()) throw new Exception("질문 없음");
		ConsultMessage message = consultMessageRepository
				.findFirstByConsult_ConsultIdAndRoleOrderByTurnNoAsc(consultId, "ASSISTANT")
				.orElseThrow(() -> new Exception("첫 답변 준비 중"));
		
		// 2. 이번 턴 번호 = 마지막 턴 + 1
		Integer turnNo = consultMessageRepository.findTopByConsult_ConsultIdOrderByTurnNoDesc(consultId)
				.map(t -> t.getTurnNo()+1)
				.orElse(1);
		
		// 3. 지난 대화 - db에서 (첫 턴은 report에서 보냄, 2터부터 가져오기 ~ 최근 10턴까지만 기억하도록)
		List<Map<String, Object>> history = consultMessageRepository
				.findByConsult_ConsultIdOrderByTurnNoAscMessageIdAsc(consultId)
				.stream()
				.filter(h -> h.getTurnNo() > 1 && h.getTurnNo() >= turnNo - 10)
				.map(h -> {
					Map<String, Object> one = new HashMap<>();
					one.put("role", h.getRole());
					one.put("content", h.getContent());
					// 표가 있으면 ㅍ도 같이
					if(h.getTableData() != null) {
						try {
							one.put("tables", objectMapper.readValue(h.getTableData(), List.class));
						} catch(Exception e) {
							// 표 글자 깨지면 글만 보냄
							e.printStackTrace();
						}
					}
					return one;
				}).collect(Collectors.toList());
		
		// 4. 질문 저장 (실습의 saveChat) 
		consultMessageRepository.save(ConsultMessageDto.builder()
				.consultId(consultId)
				.content(question.trim())
				.role("USER")
				.turnNo(turnNo)
				.build().toEntity());
		
		// 5. Python에 보낼 것 - 학생 자료 + 첫 답변 + 지난 대화 + 이번 질문
		Map<String, Object> pyBody = studentBody(consult);
		Map<String, Object> report = new HashMap<>();
		report.put("answer", message.getContent());
		report.put("tables", message.getTableData() == null ? new ArrayList<>()
			: objectMapper.readValue(message.getTableData(), List.class));
		pyBody.put("report", report);
		pyBody.put("history", history);
		pyBody.put("question", question.trim());
		
		// 6. 파이썬 호출
		// [입시 크레딧] 추가 → [대화 기본+추가] 수정: 기본 + 표 추가분 따로 선차감
		//   → 기본은 늘 확정, 표 추가분은 답에 표가 있으면 확정 · 없으면 돌려줌 (settleChat)
		String[] creditKeys = consultCreditService.reserveChat(memberId, consultId + ":" + turnNo);
		Map<String, Object> py;
		List<?> tables;
		try {
			py = aiLogService.post(memberId, "AI_ADMISSION", gradeAiURL + "/consult/chat/" + consultId, pyBody);
			if(py == null || py.get("error") != null || py.get("answer") == null) {
				throw new Exception("채팅 답변 실패 " + (py == null ? "응답 없음" : py.get("error")));
			}		
			
			// 7. 답변 저장
			tables = py.get("tables") == null ? new ArrayList<>() : (List<?>) py.get("tables");
			consultMessageRepository.save(ConsultMessageDto.builder()
					.consultId(consultId)
					.content(py.get("answer").toString())
					.role("ASSISTANT")
					.turnNo(turnNo)
					.tableData(tables.isEmpty() ? null : objectMapper.writeValueAsString(tables))
					.build().toEntity());
		} catch(Exception e) {
			consultCreditService.refundChat(memberId, creditKeys);
			throw e;
		}
		consultCreditService.settleChat(memberId, creditKeys, !tables.isEmpty());
		
		// 8. 프론트로
		Map<String, Object> result = new HashMap<>();
		result.put("turnNo", turnNo);
		result.put("answer", py.get("answer"));
		result.put("tables", tables);
		result.put("suggest", py.get("suggest") == null ? new ArrayList<>() : py.get("suggest"));
		return result;		
	}

	


	
	
	
	// 스냅샷 → Python에 보낼 학생 자료 (report, chat 둘 다 씀)
	// {type, tracks, naesin, naesinAvg, mocks, record, target}
	private Map<String, Object> studentBody(Consult consult) throws Exception {
		ConsultSummary summary = consultSummaryRepository.findById(consult.getConsultId())
				.orElseThrow(() -> new Exception("상담 스냅샷 없음"));
		Map<String, Object> base = objectMapper.readValue(summary.getBaseScore(), Map.class);
		List<Map<String, Object>> records = objectMapper.readValue(summary.getRecordSnapshot(), List.class);
		Map<String, Object> target = objectMapper.readValue(summary.getTargetSnapshot(), Map.class);
		List<?> tracks = objectMapper.readValue(consult.getTracks(), List.class);

		// 내신 → {term: "고2 2학기", avgGrade}
		List<Map<String, Object>> naesin = ((List<Map<String, Object>>) base.get("naesin"))
				.stream()
				.map(n -> {
					Map<String, Object> one = new HashMap<>();
					one.put("term", "고" + n.get("schoolGrade") + " " + n.get("semester") + "학기");
					one.put("avgGrade", n.get("avgGrade"));
					return one;
				}).collect(Collectors.toList());

		// 모의고사 → {examName, examDate, areas: [...]}
		List<Map<String, Object>> mocks = ((List<Map<String, Object>>) base.get("mock"))
				.stream()
				.map(m -> {
					Map<String, Object> exam = (Map<String, Object>) m.get("mock");
					List<Map<String, Object>> areas = ((List<Map<String, Object>>) m.get("area"))
							.stream()
							.map(a -> {
								Map<String, Object> one = new HashMap<>();
								one.put("area", a.get("area"));
								one.put("elective", a.get("elective"));
								one.put("stdScore", a.get("stdScore"));
								one.put("percentile", a.get("percentile"));
								one.put("grade", a.get("grade"));
								return one;
							}).collect(Collectors.toList());
					Map<String, Object> one = new HashMap<>();
					one.put("examName", exam.get("examName"));
					one.put("examDate", exam.get("examDate"));
					// 몇 학년 때 본 시험인지 - 지원 학년도 계산용
					one.put("schoolGrade", exam.get("schoolGrade"));
					one.put("areas", areas);
					return one;
				}).collect(Collectors.toList());

		// 학생부 → 종합 전형 고른 상담일 때만
		List<Map<String, Object>> record = !tracks.contains("JONGHAP") ? new ArrayList<>()
				: records.stream()
					.map(r -> {
						Map<String, Object> one = new HashMap<>();
						one.put("tab", r.get("tab"));
						one.put("area", r.get("area"));
						one.put("title", r.get("title"));
						one.put("gradePeriod", r.get("gradePeriod"));
						one.put("originText", r.get("originText"));
						return one;
					}).collect(Collectors.toList());

		Map<String, Object> body = new HashMap<>();
		body.put("type", consult.getType());
		body.put("tracks", tracks);
		body.put("naesin", naesin);
		body.put("naesinAvg", base.get("naesinAvg"));
		body.put("mocks", mocks);
		body.put("record", record);
		body.put("target", target);
		// 고교 유형·지역 - 회원이 가입할 때 고른 학교 정보 (학교가 없으면 null → Python에서 일반고로 처리)
		School school = consult.getMember().getSchool();
		body.put("schoolType", school == null ? null : school.getSchoolType());
		body.put("schoolRegion", school == null ? null : school.getRegion());
		// 학교 이름 - 특목고 안에서 과학고·외고·예고 등을 구분하려고
		body.put("schoolName", school == null ? null : school.getName());		
		return body;
	}

	
	// 상담 끝내기
	@Override
	public Map<String, Object> endConsult(Long memberId, Long consultId) throws Exception {
		// 1. 확인 - 내 상담, 안 끝남, 첫 답변 있음
		Consult consult = consultRepository.findByConsultIdAndMember_MemberId(consultId, memberId)
				.orElseThrow(() -> new Exception("상담 없음"));
		
		if(consult.getEndedAt() != null) throw new Exception("이미 끝난 상담");
		
		ConsultMessage message = consultMessageRepository.findFirstByConsult_ConsultIdAndRoleOrderByTurnNoAsc(consultId, "ASSISTANT")
				.orElseThrow(() -> new Exception("첫 답변 준비 중"));
		
		// report 만들 때 성적 스냅샷만 넣어둔 줄 - 여기에 요약 채움
		ConsultSummary summary = consultSummaryRepository.findById(consultId)
				.orElseThrow(() -> new Exception("상담 스냅샷 없음"));
		
		// 2. 전체 대화 - 첫턴(첫 질문+첫답변) report로 따로 보냄, 그러니까 2턴부터 끝까지
		List<ConsultMessage> all = consultMessageRepository.findByConsult_ConsultIdOrderByTurnNoAscMessageIdAsc(consultId);
		List<Map<String, Object>> history = new ArrayList<>();
		for(ConsultMessage h : all) {
			if(h.getTurnNo() <= 1) continue;
			Map<String, Object> one = new HashMap<>();
			one.put("role", h.getRole());
			one.put("content", h.getContent());
			if(h.getTableData() != null) {
				one.put("tables", objectMapper.readValue(h.getTableData(), List.class));
			}
			history.add(one);
		}
		
		// 3. 파이썬에 보낼 거 - 자료, 첫 답변, 전체 대화
		Map<String, Object> pyBody = studentBody(consult);
		Map<String, Object> report = new HashMap<>();
		report.put("answer", message.getContent());
		report.put("tables", message.getTableData() == null ? new ArrayList<>()
				: objectMapper.readValue(message.getTableData(), List.class));
		pyBody.put("report", report);
		pyBody.put("history", history);
		
		// 4. 파이썬 호출 - 요약
		// [입시 크레딧] 추가: 요약 금액 선차감 → 성공하면 확정, 실패하면 돌려줌
		String creditKey = consultCreditService.reserve(memberId, ConsultCreditService.SUMMARY, String.valueOf(consultId));
		try {
			Map<String, Object> py = aiLogService.post(memberId, "AI_ADMISSION", gradeAiURL + "/consult/summary/" + consultId, pyBody);
			
			if(py == null || py.get("error") != null || py.get("univVerdict") == null) {
				throw new Exception("요약 실패 " + (py == null ? "응답 없음" : py.get("error")));
			}
			
			// 5. 요약 저장 - JSON 칸이라 글자 · 배열 모두 JSON 글자로 바꿔서 넣음
			summary.setScoreAnalysis(objectMapper.writeValueAsString(py.get("scoreAnalysis")));
			summary.setUnivVerdict(objectMapper.writeValueAsString(py.get("univVerdict")));
			summary.setEffortDirection(objectMapper.writeValueAsString(py.get("effortDirection")));
			summary.setSeteukDirection(objectMapper.writeValueAsString(py.get("seteukDirection")));
		} catch(Exception e) {
			consultCreditService.refund(memberId, creditKey);
			throw e;
		}
		consultCreditService.complete(memberId, creditKey);
		summary.setTotalTurn(all.isEmpty() ? 1 : all.get(all.size() - 1).getTurnNo());
		consult.setEndedAt(LocalDateTime.now());
		// save없이 트랙잭션 끝날때 update
		
		// 6. 프론트로 - 끝난 시간 + 요약
		Map<String, Object> result = new HashMap<>();
		result.put("endedAt", consult.getEndedAt());
		result.put("summary", summaryMap(summary));
			
		return result;
	}
	
	// 요약 → 화면용 (JSON 글자 → 값), 아직 안 끝난 상담이면 null
	private Map<String, Object> summaryMap(ConsultSummary s) throws Exception {
		if(s.getUnivVerdict() == null) return null;
		Map<String, Object> m = new HashMap<>();
		m.put("scoreAnalysis", s.getScoreAnalysis() == null ? "" : objectMapper.readValue(s.getScoreAnalysis(), String.class));
		m.put("univVerdict", objectMapper.readValue(s.getUnivVerdict(), List.class));
		m.put("seteukDirection", s.getSeteukDirection() == null ? new ArrayList<>() : objectMapper.readValue(s.getSeteukDirection(), List.class));
		m.put("effortDirection", s.getEffortDirection() == null ? new ArrayList<>() : objectMapper.readValue(s.getEffortDirection(), List.class));		
		return m;
	}
	
	
}
