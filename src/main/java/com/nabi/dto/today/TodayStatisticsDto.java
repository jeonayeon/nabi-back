package com.nabi.dto.today;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TodayStatisticsDto {

    private boolean success;

    private LocalDate today;
    private LocalDate weekStart;
    private LocalDate weekEnd;

    private Summary summary;
    private List<WeeklyDay> weekly;

    private ScoreInfo schoolScore;
    private ScoreInfo mockScore;


    // ========================================
    // 1. 학습 요약 통계
    // ========================================

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Summary {

        private long solvedCount;
        private long correctCount;

        private BigDecimal accuracy;

        private long previousSolvedCount;
        private long previousCorrectCount;

        private BigDecimal previousAccuracy;

        private long solvedDifference;

        private BigDecimal accuracyDifference;
    }


    // ========================================
    // 2. 요일별 학습 통계
    // ========================================

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WeeklyDay {

        private String day;

        private LocalDate date;

        private Long current;

        private long previous;

        // 이번 주 과목별 풀이 문항 수
        private long korean;

        private long math;

        private long english;
    }


    // ========================================
    // 3. 내신 및 모의고사 성적
    // ========================================

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScoreInfo {

        private boolean hasData;

        private BigDecimal averageGrade;

        private String examName;

        private LocalDate examDate;
    }

}