package com.nabi.service.admin;

import java.util.List;
import java.util.Map;

import com.nabi.dto.AdmissionResultDto;
import com.nabi.dto.AiCallLogDto;
import com.nabi.dto.InquiryDto;
import com.nabi.dto.JokboDto;
import com.nabi.dto.QuestionDto;

public interface AdminDashboardService {
	
	// 1. 전체 회원 수
	Long memberCount() throws Exception;

	// 2. 등록 문제 수
	Long questionCount() throws Exception;
	
	// 3. 등록 학교 수
	Long schoolCount() throws Exception;

	// 4. AI 관련 모든 것 통째로 가져오기
	Long aiCallLogCost() throws Exception;
	List<Map<String, Object>> aiCallLogDonutChart() throws Exception;
	List<Map<String, Object>> aiCallLogLineChart() throws Exception;
	List<AiCallLogDto> aiCallLogError() throws Exception;
	
	// 5. 미답변 문의
	List<InquiryDto> inquiryPending() throws Exception;

	// 6. 검수 대기 족보
	List<JokboDto> jokboPending() throws Exception;
	
	// 7. 검수 대기 문제
	List<QuestionDto> questionPending() throws Exception;
	
	// 8. 대기 합격 인증
	List<AdmissionResultDto> admissionResultPending() throws Exception;

	// 9. 처리 대기 건수 — 대시보드 탭 뱃지용
	Map<String, Long> pendingCounts() throws Exception;
}
