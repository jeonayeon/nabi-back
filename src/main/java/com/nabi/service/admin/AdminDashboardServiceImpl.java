package com.nabi.service.admin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.nabi.dto.AdmissionResultDto;
import com.nabi.dto.AiCallLogDto;
import com.nabi.dto.InquiryDto;
import com.nabi.dto.JokboDto;
import com.nabi.dto.QuestionDto;
import com.nabi.entity.AdmissionResult;
import com.nabi.entity.AiCallLog;
import com.nabi.entity.Inquiry;
import com.nabi.entity.Jokbo;
import com.nabi.entity.Question;
import com.nabi.repository.AdmissionResultRepository;
import com.nabi.repository.AiCallLogRepository;
import com.nabi.repository.InquiryRepository;
import com.nabi.repository.JokboRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.QuestionRepository;
import com.nabi.repository.SchoolRepository;



@Service
public class AdminDashboardServiceImpl implements AdminDashboardService {

	@Autowired
	private MemberRepository memberRepository;
	
	@Autowired
	private QuestionRepository questionRepository;
	
	@Autowired
	private SchoolRepository schoolRepository;
	
	@Autowired
	private AiCallLogRepository aiCallLogRepository;
	
	@Autowired
	private InquiryRepository inquiryRepository;
	
	@Autowired
	private JokboRepository jokboRepository;
	
	@Autowired
	private AdmissionResultRepository admissionResultRepository;
	
	
	
	// 1. 전체 회원 수
	@Override
	public Long memberCount() throws Exception {
		
		return memberRepository.count();
	}

	// 2. 등록 문제 수
	@Override
	public Long questionCount() throws Exception {
		
		return questionRepository.count();
	}
	
	// 3. 등록 학교 수
	@Override
	public Long schoolCount() throws Exception {
		
		return schoolRepository.count();
	}

	// 4. AI 관련 모든 것 통째로 가져오기
	@Override
	public Long aiCallLogCost() throws Exception {
		
		return aiCallLogRepository.sumCost();
	}

	@Override
	public List<Map<String, Object>> aiCallLogDonutChart() throws Exception {
		
		List<Object[]> rows = aiCallLogRepository.countByFeature();
		
		List<Map<String, Object>> result = new ArrayList<>();
		for (Object[] row : rows) {
			Map<String, Object> m = new HashMap<>();
			m.put("label", row[0]);
			m.put("value", row[1]);
			result.add(m);
		}
		
		return result;
	}
	
	@Override
	public List<Map<String, Object>> aiCallLogLineChart() throws Exception {
		
		List<Object[]> rows = aiCallLogRepository.countByDay();
		
		List<Map<String, Object>> result = new ArrayList<>();
		for (Object[] row : rows) {
			Map<String, Object> m = new HashMap<>();
			m.put("label", row[0]);
			m.put("value", row[1]);
			result.add(m);
		}
		
		return result;
	}

	@Override
	public List<AiCallLogDto> aiCallLogError() throws Exception {
		
		List<AiCallLog> aiCallLog = aiCallLogRepository.findTop3ByStatusOrderByCreatedAtDesc("ERROR");
		
		return aiCallLog.stream().map(AiCallLog::toDto).collect(Collectors.toList());
	}

	// 5. 미답변 문의
	@Override
	public List<InquiryDto> inquiryPending() throws Exception {
		
		// 문의 상태는 "WAIT"(미답변) / "COMPLETED"(답변완료) 두 값만 사용 — PENDING 아님
		List<Inquiry> inquiry = inquiryRepository.findTop3ByStatusOrderByCreatedAtDesc("WAIT");
		
		return inquiry.stream().map(Inquiry::toDto).collect(Collectors.toList());
	}

	// 6. 검수 대기 족보
	@Override
	public List<JokboDto> jokboPending() throws Exception {
		
		List<Jokbo> jokbo = jokboRepository.findTop3ByStatusOrderByCreatedAtDesc("PENDING");
		
		return jokbo.stream().map(Jokbo::toDto).collect(Collectors.toList());
	}

	// 7. 검수 대기 문제
	@Override
	public List<QuestionDto> questionPending() throws Exception {

		List<Question> question = questionRepository.findTop3ByReviewStatusOrderByCreatedAtDesc("PENDING");
		
		return question.stream().map(Question::toDto).collect(Collectors.toList());
	}

	// 8. 대기 합격 인증
	@Override
	public List<AdmissionResultDto> admissionResultPending() throws Exception {

		List<AdmissionResult> admissionResult = admissionResultRepository.findTop3ByVerificationStatusOrderByCreatedAtDesc("PENDING");
		
		return admissionResult.stream().map(AdmissionResult::toDto).collect(Collectors.toList());
	}

	// 9. 처리 대기 건수 — 대시보드 탭 뱃지용
	@Override
	public Map<String, Long> pendingCounts() throws Exception {
		Map<String, Long> counts = new HashMap<>();
		counts.put("inquiry", inquiryRepository.countByStatus("WAIT"));
		counts.put("jokbo", jokboRepository.countByStatus("PENDING"));
		counts.put("problem", questionRepository.countByReviewStatus("PENDING"));
		counts.put("cert", admissionResultRepository.countByVerificationStatus("PENDING"));
		counts.put("aiError", aiCallLogRepository.countByStatus("ERROR"));
		return counts;
	}

}
