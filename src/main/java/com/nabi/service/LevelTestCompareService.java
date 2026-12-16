package com.nabi.service;

import com.nabi.dto.leveltest.LevelTestCompareResponseDto;

public interface LevelTestCompareService {

    LevelTestCompareResponseDto getCompare(
            Long memberId,
            Long sessionId
    );
}