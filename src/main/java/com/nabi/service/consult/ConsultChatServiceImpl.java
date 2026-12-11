package com.nabi.service.consult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.dto.ConsultMessageDto;
import com.nabi.entity.Consult;
import com.nabi.entity.ConsultMessage;
import com.nabi.entity.ConsultSummary;
import com.nabi.repository.ConsultMessageRepository;
import com.nabi.repository.ConsultRepository;
import com.nabi.repository.ConsultSummaryRepository;


@Service
@Transactional
public class ConsultChatServiceImpl implements ConsultChatService {

	@Autowired
	private ConsultRepository consultRepository;
	@Autowired
	private ConsultMessageRepository consultMessageRepository;
	@Autowired
	private ConsultSummaryRepository consultSummaryRepository;
	@Autowired
	private ObjectMapper objectMapper;
	
	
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
		
		// 3. 상담 당시 학생 스냅샷 가져오기 - 글자(JSON) → Map / List
		// 상담 스냅샷 조회
		ConsultSummary summary = consultSummaryRepository.findById(consultId)
				.orElseThrow(() -> new Exception("상담 스냅샷 없음"));
		
		// JSON 문자열로 저장된 성적 자료 map으로 변환
		Map<String, Object> base = objectMapper.readValue(summary.getBaseScore(), Map.class);
		// 학생부 자료
		List<Map<String, Object>> records = objectMapper.readValue(summary.getRecordSnapshot(), List.class);
		// 목표
		Map<String, Object> target = objectMapper.readValue(summary.getTargetSnapshot(), Map.class);
		
		
		// 4. 파이썬에 보낼 모양
		// 필요한 데이터만 골라서 새로 구성
		
		// 4-1. 내신 자료 정리 → {term: "고2 2학기", avgGrade}
	    // base 안의 "naesin" 항목을 List로 가져옴
	    // 각 내신 자료를 하나씩 꺼내서 필요한 정보만 새 Map에 담음
		List<Map<String, Object>> naesin = ((List<Map<String, Object>>) base.get("naesin"))
				.stream()
				.map(n -> { // n = 내신 자료 한 건
					// 파이썬으로 보낼 내신 자료 한 건을 담을 map
					Map<String, Object> one = new HashMap<>();
					// 학년과 학기를 보기 쉬운 문자열로 합침
					// 예: schoolGrade가 2, semester가 2이면 "고2 2학기"
					one.put("term", "고" + n.get("schoolGrade") + " " + n.get("semester") + "학기");
					one.put("avgGrade", n.get("avgGrade"));
					// 정리한 내신 자료 한 건을 반환
					return one;
				}).collect(Collectors.toList()); // // map에서 만든 결과들을 다시 List로 모음
		
		// 4-2. 모의고사 자료 정리 → {examName, examDate, areas: [{area, elective, stdScore, percentile, grade}]}
		// base 안의 "mock" 항목을 List로 가져옴
		List<Map<String, Object>> mocks = ((List<Map<String, Object>>) base.get("mock"))
				.stream()
				.map(m -> { // 모의고사 자료 한 건
					// 모의고사 기본 정보 들어있는 map
					// 예: 시험 이름, 날짜
					Map<String, Object> exam = (Map<String, Object>) m.get("mock");
					// 해당 모의고사에서 과목별로 받은 성적 자료
					List<Map<String, Object>> areas = ((List<Map<String, Object>>) m.get("area"))
							.stream()
							.map(a -> { // 과목별 성적 한 건
								// 파아ㅣ썬에 보낼 과목별 성적 담을 map
								Map<String, Object> one = new HashMap<>();
								one.put("area", a.get("area")); // 과목 영역
								one.put("elective", a.get("elective")); // 선택 과목
								one.put("stdScore", a.get("stdScore")); // 표준점수
								one.put("percentile", a.get("percentile")); // 백분위
								one.put("grade", a.get("grade")); // 등급
								return one;								
							}).collect(Collectors.toList()); // 과목별 성적을 list로 모음
					// 모의고사 한 건의 최종 정보 담을 map
					Map<String, Object> one = new HashMap<>();
					one.put("examName", exam.get("examName"));
					one.put("examDate", exam.get("examDate"));
					one.put("areas", areas);  // 해당 시험의 과목별 성적 목록
					return one;
				}).collect(Collectors.toList()); // 모의고사별 결과를 List로 모음
		
		// 4-3. 학생부 자료 정리 → {tab, area, title, gradePeriod, originText}
		// records에서 학생부 자료를 한 건씩 꺼내 필요한 항목만 새로 구성
		List<?> tracks = objectMapper.readValue(consult.getTracks(), List.class);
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
		
		// 4-4. 학생이 처음 작성한 질문 가져오기 - 없으면 빈 글자
		// 해당 상담에서 가장 먼저 작성한 USER 메시지를 조회
	    // USER = 학생이 작성한 메시지
		String question = consultMessageRepository
				.findFirstByConsult_ConsultIdAndRoleOrderByTurnNoAsc(consultId, "USER")
				// 메시지가 있으면 내용(content)을 가져옴
				.map(msg -> msg.getContent())
				// 첫 질문이 없으면 빈 문자열 사용
				.orElse("");
		
		// 4-5. Python에 보낼 최종 데이터 만들기
		// 파이썬 서버로 전달할 데이터를 하나의 map에 모음
		Map<String, Object> pyBody = new HashMap<>();
		// 상담 유형 : 수시 또는 정시
		pyBody.put("type", consult.getType());
		// 선택한 전형 목록
		pyBody.put("tracks", tracks);
		// 학기별 내신 자료
		pyBody.put("naesin", naesin);
		// 전체 내신 평균
		pyBody.put("naesinAvg", base.get("naesinAvg"));
		// 모의고사 자료
		pyBody.put("mocks", mocks);
		// 학생부 자료
		pyBody.put("record", record);
		// 목표 대학과 희망 계열 자료
		pyBody.put("target", target);
		// 처음 질문
		pyBody.put("question", question);
		
		
		// 5. 파이썬 호출, 상담 요청 보내기
		// RestTemplate을 사용해 파이썬 서버에 POST 요
		// pyBody : 파이썬으로 전달할 학생 자료
		// Map.class : 파이썬 응답을 Map 형태로 받는다는 의미
		Map<String, Object> py = new RestTemplate()
				.postForObject("http://localhost:8001/consult/report", pyBody, Map.class);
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
				.map(msg -> msg.getContent())
				.orElse(""));
		// 제목
		result.put("title", consult.getTitle());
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
	public Map<String, Object> sendChat(Long memberId, Long consultId, String question,
			List<Map<String, Object>> history) throws Exception {
		// 1. 확인 - 내 상담, 질문 있음, 첫답변 있음
		Consult consult = consultRepository.findByConsultIdAndMember_MemberId(consultId, memberId)
				.orElseThrow(() -> new Exception("상담 없음"));
		if(question == null || question.trim().isEmpty()) throw new Exception("질문 없음");
		ConsultMessage message = consultMessageRepository
				.findFirstByConsult_ConsultIdAndRoleOrderByTurnNoAsc(consultId, "ASSISTANT")
				.orElseThrow(() -> new Exception("첫 답변 준비 중"));
		
		// 2. 파이썬에 보낼 것 - 학생 자료
		Map<String, Object> pyBody = studentBody(consult);
		
		// 2-1. 첫답변, 판정 기준 유지용
		Map<String, Object> report = new HashMap<>();
		report.put("answer", message.getContent());
		report.put("tables", message.getTableData() == null ? new ArrayList<>()
				: objectMapper.readValue(message.getTableData(), List.class));
		pyBody.put("report", report);		
		
		// 2-2. 지난 대화 - 프론트가 보내 준 것, 최근 20개(10턴)만
		List<Map<String, Object>> recent = history == null ? new ArrayList<>()
				: history.subList(Math.max(0, history.size() - 20), history.size());
		pyBody.put("history", recent);		
		
		// 2-3. 이번 질문
		pyBody.put("question", question.trim());
		
		// 3. Python 호출
		Map<String, Object> py = new RestTemplate()
				.postForObject("http://localhost:8001/consult/chat/" + consultId, pyBody, Map.class);
		if(py == null || py.get("error") != null || py.get("answer") == null) {
			throw new Exception("채팅 답변 실패 " + (py == null ? "응답 없음" : py.get("error")));
		}		
		
		// 4. 프론트로 (저장은 나중에)
		Map<String, Object> result = new HashMap<>();
		result.put("answer", py.get("answer"));
		result.put("tables", py.get("tables") == null ? new ArrayList<>() : py.get("tables"));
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
		return body;
	}
	
}
