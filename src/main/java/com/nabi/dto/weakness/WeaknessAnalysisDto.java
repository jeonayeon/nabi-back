package com.nabi.dto.weakness;

import java.math.BigDecimal;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeaknessAnalysisDto {

    // ========================================
    // 1. 응답 기본 정보
    // ========================================
    private Boolean success;

    private String subjectCode;

    private String subjectName;


    // ========================================
    // 2. 약점 분석 요약 통계
    // ========================================
    private Summary summary;


    // ========================================
    // 3. 약점 단원 목록
    // ========================================
    private List<WeakUnit> weakUnits;


    // ========================================
    // 4. 오답 원인별 통계
    // ========================================
    private List<WrongReason> wrongReasons;


    // ========================================
    // 5. 보강 현황
    // ========================================
    private Reinforcement reinforcement;


    private String message;


    // ========================================
    // 내부 DTO 1. 약점 분석 요약
    // ========================================
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Summary {

        private Long analyzedCount;

        private Long correctCount;

        private Long incorrectCount;

        private BigDecimal accuracy;

        private BigDecimal completionRate;

        private String topReasonType;

        private String topReasonLabel;
    }


    // ========================================
    // 내부 DTO 2. 단원별 약점 분석
    // ========================================
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WeakUnit {

        private Integer rank;

        private String unitName;

        private Long solvedCount;

        private Long correctCount;

        private Long incorrectCount;

        private BigDecimal accuracy;

        private Long unresolvedCount;

        private Long resolvedCount;

        private String topReasonType;

        private String topReasonLabel;
    }


    // ========================================
    // 내부 DTO 3. 오답 원인별 통계
    // ========================================
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WrongReason {

        private String reasonType;

        private String reasonLabel;

        private Long count;

        private BigDecimal percentage;
    }


    // ========================================
    // 내부 DTO 4. 보강 현황
    // ========================================
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Reinforcement {

        private Long totalWrongCount;

        private Long resolvedCount;

        private Long unresolvedCount;

        private BigDecimal completionRate;
    }
}