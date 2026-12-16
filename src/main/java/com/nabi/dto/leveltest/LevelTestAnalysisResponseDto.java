
package com.nabi.dto.leveltest;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LevelTestAnalysisResponseDto {

    private Boolean success;

    private Long sessionId;

    private AnalysisResult analysis;

    private String message;


    // ========================================
    // 1. 종합 학습 분석
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AnalysisResult {

        private String overallLevel;

        private String summary;

        private List<String> strengths;

        private List<String> weaknesses;

        private List<SubjectAnalysis> subjectAnalyses;

        private List<Recommendation> recommendations;

        private String studyDirection;

        private String caution;
    }


    // ========================================
    // 2. 과목별 학습 분석
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SubjectAnalysis {

        private String subjectCode;

        private String subjectName;

        private String level;

        private String summary;

        private List<String> strengths;

        private List<String> weaknesses;

        private String difficultyAnalysis;

        private String recommendedDirection;
    }


    // ========================================
    // 3. 우선 학습 추천
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Recommendation {

        private Integer priority;

        private String subjectCode;

        private String subjectName;

        private String unitName;

        private String reason;

        private String studyMethod;
    }
}
