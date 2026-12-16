package com.nabi.service;

import com.nabi.dto.grading.GradingQueryResponseDto;
import com.nabi.dto.grading.GradingQueryQuestionDto;

public interface GradingQueryService {

    // 제출별 최종 성공 채점 결과 조회
    GradingQueryResponseDto getGradingResult(
            Long memberId,
            Long submissionId
    );
    
	// ========================================
	// 2. 풀이내역 문항 상세 조회
	// ========================================
	GradingQueryQuestionDto getHistoryQuestion(
	        Long memberId,
	        Long resultId
	);

}