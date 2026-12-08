package com.nabi.service;

import com.nabi.dto.grading.GradingQueryResponseDto;

public interface GradingQueryService {

    // 제출별 최종 성공 채점 결과 조회
    GradingQueryResponseDto getGradingResult(
            Long memberId,
            Long submissionId
    );

}