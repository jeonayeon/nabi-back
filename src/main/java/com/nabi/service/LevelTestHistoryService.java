package com.nabi.service;

import com.nabi.dto.leveltest.LevelTestSubjectHistoryDto;
import com.nabi.dto.leveltest.LevelTestHistoryResponseDto;

public interface LevelTestHistoryService {

    LevelTestHistoryResponseDto getHistory(
            Long memberId
    );

    LevelTestSubjectHistoryDto getSubjectHistory(Long memberId, String subject, int page);
}
