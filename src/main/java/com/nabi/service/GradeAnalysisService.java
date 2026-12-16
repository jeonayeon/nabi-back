package com.nabi.service;

import com.nabi.dto.grade.GradeAnalysisDto;

public interface GradeAnalysisService {

    // ========================================
    // 1. 내신·모의고사 성적 분석 조회
    // ========================================
    GradeAnalysisDto getGradeAnalysis(
        Long memberId,
        String gradeType
    );
}