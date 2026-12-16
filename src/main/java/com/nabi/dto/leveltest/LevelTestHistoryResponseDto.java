
package com.nabi.dto.leveltest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LevelTestHistoryResponseDto {

    private Boolean success;

    // ========================================
    // 1. 응시 기록 통계
    // ========================================

    private Long totalCount;

    private Long completedCount;

    private Long pendingAnalysisCount;

    private Boolean hasInProgressTest;

    private Long inProgressSessionId;

    private BigDecimal latestScoreRate;

    private BigDecimal highestScoreRate;


    // ========================================
    // 2. 전체 응시 기록
    // ========================================

    private List<HistoryItem> histories;

    private String message;


    // ========================================
    // 3. 개별 응시 기록 DTO
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HistoryItem {

        // 응시 식별 정보
        private Long sessionId;

        private String status;

        private Boolean latest;


        // 학년 정보
        private Integer gradeLevel;

        private String gradeName;


        // 응시 목표 및 범위
        private String goal;

        private String goalName;

        private Map<String, String> scopes;


        // 응시 과목
        private List<String> subjects;

        private List<String> subjectNames;


        // 응시 시간
        private LocalDateTime startedAt;

        private LocalDateTime submittedAt;

        private LocalDateTime completedAt;

        private Integer timeLimitMinutes;

        private Integer elapsedSeconds;


        // 채점 결과
        private Integer totalQuestionCount;

        private Integer correctCount;

        private Integer wrongCount;

        private Integer answeredCount;

        private Integer unknownCount;

        private Integer unansweredCount;

        private BigDecimal scoreRate;


        // AI 종합 학습 수준
        private String overallLevel;


        // 과목별 결과
        private List<SubjectResult> subjectResults;


        // 기능 활성화 여부
        private Boolean canViewResult;

        private Boolean canCompare;

        private Boolean canAnalyze;
    }


    // ========================================
    // 4. 과목별 채점 결과 DTO
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SubjectResult {

        private String subjectCode;

        private String subjectName;

        private Integer totalQuestionCount;

        private Integer correctCount;

        private Integer wrongCount;

        private Integer unknownCount;

        private Integer unansweredCount;

        private BigDecimal scoreRate;
    }
}
