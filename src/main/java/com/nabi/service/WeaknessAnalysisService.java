package com.nabi.service;

import com.nabi.dto.weakness.WeaknessAnalysisDto;

public interface WeaknessAnalysisService {

    // ========================================
    // 1. 과목별 약점 분석 조회
    // ========================================
    WeaknessAnalysisDto getWeaknessAnalysis(
        Long memberId,
        String subjectCode
    );
}