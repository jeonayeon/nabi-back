
package com.nabi.dto.leveltest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LevelTestHomeResponseDto {

    private Boolean success;

    // ========================================
    // 1. 전체 응시 통계
    // ========================================

    private Boolean isTestCompleted;

    private Long totalSessionCount;

    private Long submittedCount;

    private Long completedCount;

    private Boolean hasInProgressTest;

    private Boolean hasPendingAnalysis;


    // ========================================
    // 2. 진행 중인 테스트
    // ========================================

    private InProgressTest inProgressTest;


    // ========================================
    // 3. 최근 분석 완료 결과
    // ========================================

    private RecentResult recentResult;


    // ========================================
    // 4. AI 분석 미완료 테스트
    // ========================================

    private List<PendingAnalysis> pendingAnalyses;

    private String message;


    // ========================================
    // 진행 중인 테스트 DTO
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InProgressTest {

        private Long sessionId;

        private Integer gradeLevel;

        private String gradeName;

        private String goal;

        private String goalName;

        private List<String> subjects;

        private List<String> subjectNames;

        private String status;

        private Integer timeLimitMinutes;

        private Integer remainingSeconds;

        private Boolean timerRunning;

        private Boolean expired;

        private Integer totalQuestionCount;

        private Integer answeredCount;

        private Integer unknownCount;

        private Integer unansweredCount;

        private Integer progressRate;

        private LocalDateTime startedAt;
    }


    // ========================================
    // 최근 분석 완료 결과 DTO
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RecentResult {

        private Long sessionId;

        private Integer gradeLevel;

        private String gradeName;

        private List<String> subjects;

        private List<String> subjectNames;

        private Integer totalQuestionCount;

        private Integer correctCount;

        private BigDecimal scoreRate;

        private String overallLevel;

        private LocalDateTime startedAt;

        private LocalDateTime completedAt;
    }


    // ========================================
    // AI 분석 미완료 테스트 DTO
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PendingAnalysis {

        private Long sessionId;

        private String gradeName;

        private List<String> subjects;

        private List<String> subjectNames;

        private String status;

        private BigDecimal scoreRate;

        private LocalDateTime submittedAt;
    }
}
