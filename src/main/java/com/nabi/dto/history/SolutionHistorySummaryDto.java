package com.nabi.dto.history;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SolutionHistorySummaryDto {

    // 조회 연도
    private Integer year;

    // 조회 월
    private Integer month;

    // 전체 풀이 문항 수
    private Long solvedCount;

    // 정답 문항 수
    private Long correctCount;

    // 오답 문항 수
    private Long incorrectCount;

    // 정답률 (%)
    private BigDecimal accuracy;

}