package com.nabi.service;

import com.nabi.dto.LevelTestStatusResponseDto;

public interface LevelTestService {

    // ========================================
    // 1. 회원별 레벨테스트 완료 여부 조회
    // ========================================
    LevelTestStatusResponseDto getLevelTestStatus(
            Long memberId
    );

}