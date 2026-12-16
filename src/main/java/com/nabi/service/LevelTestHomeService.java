package com.nabi.service;

import com.nabi.dto.leveltest.LevelTestHomeResponseDto;

public interface LevelTestHomeService {

    LevelTestHomeResponseDto getHome(Long memberId);
}