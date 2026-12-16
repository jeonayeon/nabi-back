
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
public class LevelTestCompareResponseDto {

    private Boolean success;

    private Boolean canCompare;

    private Long baseSessionId;

    private Integer comparisonCount;

    private ComparisonSession baseSession;

    private List<ComparisonSession> availableSessions;

    private List<ComparisonSession> comparisonSessions;

    private List<SubjectComparison> subjectComparisons;

    private String caution;

    private String message;


    // ========================================
    // 1. 비교 대상 시험 정보
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ComparisonSession {

        private Long sessionId;

        private Integer gradeLevel;

        private String gradeName;

        private String goal;

        private String goalName;

        private Map<String, String> scopes;

        private List<String> subjects;

        private List<String> subjectNames;

        private LocalDateTime startedAt;

        private LocalDateTime completedAt;

        private Integer totalQuestionCount;

        private Integer correctCount;

        private BigDecimal scoreRate;

        private Integer elapsedSeconds;

        private String overallLevel;

        private Boolean canCompare;
    }


    // ========================================
    // 2. 과목별 비교 결과
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SubjectComparison {

        private String subjectCode;

        private String subjectName;

        private Integer comparisonCount;

        private BigDecimal previousScoreRate;

        private BigDecimal currentScoreRate;

        private BigDecimal scoreChange;

        private List<ScorePoint> scoreTrend;

        private List<UnitTrend> unitTrends;

        private List<WeakUnit> persistentWeakUnits;
    }


    // ========================================
    // 3. 정답률 그래프 데이터
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScorePoint {

        private Long sessionId;

        private LocalDateTime startedAt;

        private Integer totalQuestionCount;

        private Integer correctCount;

        private BigDecimal scoreRate;

        private Integer elapsedSeconds;
    }


    // ========================================
    // 4. 단원별 성취도 추이
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UnitTrend {

        private String unitName;

        private List<UnitScore> scores;

        private BigDecimal previousRate;

        private BigDecimal currentRate;

        private BigDecimal change;
    }


    // ========================================
    // 5. 시험별 단원 정답률
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UnitScore {

        private Long sessionId;

        private Boolean included;

        private Integer totalQuestionCount;

        private Integer correctCount;

        private BigDecimal correctRate;
    }


    // ========================================
    // 6. 지속적인 취약 단원
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WeakUnit {

        private String subjectCode;

        private String subjectName;

        private String unitName;

        private Integer appearedCount;

        private Integer weakCount;

        private BigDecimal latestRate;

        private String message;
    }
}
