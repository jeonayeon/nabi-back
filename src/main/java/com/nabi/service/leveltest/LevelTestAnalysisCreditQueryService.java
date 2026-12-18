package com.nabi.service.leveltest;

import com.nabi.dto.leveltest.LevelTestAnalysisCreditDto;

public interface LevelTestAnalysisCreditQueryService {

    LevelTestAnalysisCreditDto getAnalysisCredit(
            Long memberId,
            Long sessionId
    );
}