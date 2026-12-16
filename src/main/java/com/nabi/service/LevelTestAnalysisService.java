package com.nabi.service;

import com.nabi.dto.leveltest.LevelTestAnalysisResponseDto;

public interface LevelTestAnalysisService {

    LevelTestAnalysisResponseDto analyzeTest(
            Long memberId,
            Long sessionId
    );
}