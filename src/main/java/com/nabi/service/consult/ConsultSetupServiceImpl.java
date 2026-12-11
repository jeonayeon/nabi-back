package com.nabi.service.consult;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.dto.ConsultDto;
import com.nabi.dto.ConsultMessageDto;
import com.nabi.dto.MockScoreDto;
import com.nabi.dto.RecordItemDto;
import com.nabi.entity.Consult;
import com.nabi.entity.ConsultSummary;
import com.nabi.repository.ConsultMessageRepository;
import com.nabi.repository.ConsultRepository;
import com.nabi.repository.ConsultSummaryRepository;
import com.nabi.service.mypage.GoalService;
import com.nabi.service.mypage.RecordService;
import com.nabi.service.mypage.ScoreService;

@Service
@Transactional
public class ConsultSetupServiceImpl implements ConsultSetupService {
	
	@Autowired
	private GoalService goalService;
	@Autowired
	private ScoreService scoreService;
	@Autowired
	private RecordService recordService;
	
	@Autowired
	private ConsultRepository consultRepository;
	@Autowired
	private ConsultMessageRepository consultMessageRepository;
	@Autowired
	private ConsultSummaryRepository consultSummaryRepository;
	
	// 자바 객체 → JSON 글자(스프링이 기본으로 만들어 둠)
	@Autowired
	private ObjectMapper objectMapper;
	
	// 상담 설정 화면 - 한번에 다 가져오기
	@Override
	public Map<String, Object> getSetup(Long memberId) throws Exception {
		Map<String, Object> result = new HashMap<>();
		
		// 1. 목표, 진로 (전형, 계열, 목표 학교) - 저장된거 없으면 null
		result.put("goal", goalService.getGoal(memberId));
		
		// 2. 내신 - 학기 목록 + 전체 평균
		result.put("naesin", scoreService.getNaesinList(memberId));
		result.put("naesinAvg", scoreService.naesinTotalAvg(memberId));
		
		// 3. 모의고사 - 회차마다 영역 등급
		List<Map<String, Object>> mocks = new ArrayList<>();
		for(MockScoreDto m : scoreService.getMockList(memberId)) {
			Map<String, Object> one = new HashMap<>();
			// 시험 이름·날짜·평균
			one.put("mock", m);
			// 영역별 등급
			one.put("area", scoreService.getMockDetail(memberId, m.getMockId()));
			mocks.add(one);
		}
		result.put("mock", mocks);
		
		// 4. 학생부 - 탭별 개수 + 파일 정보
		List<RecordItemDto> items = recordService.getRecordList(memberId);
		Map<String, Long> counts = items.stream()
				.collect(Collectors.groupingBy
							(it -> it.getTab(), Collectors.counting()));
		
		// 항목 탭별 개수
		result.put("recordCounts", counts);
		result.put("recordFile", recordService.getRecordFile(memberId)); // 없으면 null
		
		return result;
		
	}

	// 상담 시작
	@Override
	public Long startConsult(Long memberId, Map<String, Object> body) throws Exception {
		// 1. 받은 값 꺼내기
		String type = (String)body.get("type");
		if(!"SUSI".equals(type) && !"JEONGSI".equals(type)) throw new Exception("상담 주제 없음");
		List<?> tracks = (List<?>) body.getOrDefault("tracks", new ArrayList<>());
		List<Long> mockIds = ((List<?>) body.getOrDefault("mockIds", new ArrayList<>()))
								.stream()
								.map(id -> Long.valueOf(id.toString()))
								.collect(Collectors.toList());
		String question = body.get("question") == null ? ""
						: body.get("question").toString().trim();
		
		// 빈 값 막기 - 수시는 전형, 정시는 모의고사, 없이 상담은 계열 필수
		boolean useGoal = Boolean.TRUE.equals(body.get("useGoal"));
		List<?> fields = (List<?>) body.getOrDefault("fields", new ArrayList<>());
		if("SUSI".equals(type) && tracks.isEmpty()) throw new Exception("전형을 하나 이상 골라 주세요");
		if("JEONGSI".equals(type) && mockIds.isEmpty()) throw new Exception("모의고사를 하나 이상 골라 주세요");
		if(!useGoal && fields.isEmpty()) throw new Exception("없이 상담은 희망 계열을 하나 이상 골라 주세요");
		List<?> univ = (List<?>) body.getOrDefault("univ", new ArrayList<>());
		if(useGoal && univ.isEmpty()) throw new Exception("목표 학교 · 학과를 하나 이상 체크하거나 [없이 상담]을 골라 주세요");		
		
		
		// 2. consult - 제목 수시+날짜, 정시+날짜
		String title = LocalDate.now().format(DateTimeFormatter.ofPattern("yy.MM.dd"))
				+ ("SUSI".equals(type) ? " 수시" : " 정시") + " 상담";
		
		Consult consult = ConsultDto.builder()
				.memberId(memberId)
				.type(type)
				.tracks(objectMapper.writeValueAsString(tracks))
				.title(title)
				.build().toEntity();
		
		consultRepository.save(consult); // 저장하면 consultId가 채워짐
		
		// 3. 기준 성적 스냅샷 - 내신 전체 + 체크한 모의고사만, db에서 다시 꺼냄
		Map<String, Object> base = new HashMap<>();
		base.put("naesin", scoreService.getNaesinList(memberId));
		base.put("naesinAvg", scoreService.naesinTotalAvg(memberId));
		List<Map<String, Object>> mocks = new ArrayList<>();
		for(MockScoreDto m : scoreService.getMockList(memberId)) {
			if(!mockIds.contains(m.getMockId())) continue; // 체크 안한건 제외
			Map<String, Object> one = new HashMap<>();
			one.put("mock", m);
			one.put("area", scoreService.getMockDetail(memberId, m.getMockId()));
			mocks.add(one);
		}
		base.put("mock", mocks);
		
		// 4. 목표 스냅샷 - 이 상담에서 고른 그대로
		Map<String, Object> target = new HashMap<>();
		target.put("useGoal", body.getOrDefault("useGoal", false));
		target.put("fields", body.getOrDefault("fields", new ArrayList<>()));
		target.put("univ", body.getOrDefault("univ", new ArrayList<>()));
		
		// 5. consult_summary - 시작할때 스냅샷만, 분석은 ai가
		ConsultSummary summary = ConsultSummary.builder()
				.consultId(consult.getConsultId())
				.consult(consult)
				.baseScore(objectMapper.writeValueAsString(base))
				.recordSnapshot(objectMapper.writeValueAsString(recordService.getRecordList(memberId)))
				.targetSnapshot(objectMapper.writeValueAsString(target))
				.totalTurn(0)
				.build();
		consultSummaryRepository.save(summary);
		
		// 6. 첫 질문 있으면 첫 메시지로
		if(!question.isEmpty()) {
			consultMessageRepository.save(ConsultMessageDto.builder()
					.consultId(consult.getConsultId())
					.role("USER")
					.turnNo(1)
					.content(question)
					.build().toEntity());
		}
		return consult.getConsultId();
	}

}
