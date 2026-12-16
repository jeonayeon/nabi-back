package com.nabi.service;

import java.time.LocalDate;

import com.nabi.dto.history.SolutionHistoryResponseDto;
import com.nabi.dto.history.SolutionHistorySummaryDto;

public interface SolutionHistoryService {

    // 1. 월간 풀이 통계 조회
    SolutionHistorySummaryDto getSummary(
        Long memberId,
        Integer year,
        Integer month
    );

    // 2. 날짜별 풀이내역 조회
    SolutionHistoryResponseDto getHistory(
        Long memberId,
        LocalDate date,
        String learningType,
        String subjectCode,
        String planType,
        String keyword,
        Integer page,
        Integer size
    );

}