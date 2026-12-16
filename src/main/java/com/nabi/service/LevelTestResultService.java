package com.nabi.service;

import com.nabi.dto.leveltest.LevelTestResultResponseDto;

public interface LevelTestResultService {

    LevelTestResultResponseDto getResult(
            Long memberId,
            Long sessionId
    );
}