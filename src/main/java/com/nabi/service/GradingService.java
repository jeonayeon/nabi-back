package com.nabi.service;

import com.nabi.dto.grading.GradingRequestDto;
import com.nabi.dto.grading.GradingResponseDto;

public interface GradingService {

    // AI 채점 요청 처리
    GradingResponseDto grade(
            Long memberId,
            Long submissionId,
            GradingRequestDto request
    );

}