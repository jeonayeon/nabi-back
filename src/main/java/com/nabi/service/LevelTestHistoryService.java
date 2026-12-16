package com.nabi.service;

import com.nabi.dto.leveltest.LevelTestHistoryResponseDto;

public interface LevelTestHistoryService {

    LevelTestHistoryResponseDto getHistory(
            Long memberId
    );
}