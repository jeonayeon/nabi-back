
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
public class LevelTestSubmitResponseDto {

    private Boolean success;

    private Long sessionId;

    private String status;

    private Boolean expired;

    private Integer remainingSeconds;

    private LocalDateTime submittedAt;

    // 전체 채점 결과
    private ScoreSummary score;

    // 단원별 약점 목록
    private List<WeakUnit> weakUnits;

    private String message;


    // ========================================
    // 전체 채점 결과
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScoreSummary {

        private Integer totalQuestionCount;

        private Integer correctCount;

        private Integer wrongCount;

        private Integer answeredCount;

        private Integer unknownCount;

        private Integer unansweredCount;

        private BigDecimal scoreRate;

        private List<SubjectScore> subjectScores;
    }


    // ========================================
    // 과목별 채점 결과
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SubjectScore {

        private String subjectCode;

        private String subjectName;

        private Integer totalQuestionCount;

        private Integer correctCount;

        private Integer wrongCount;

        private Integer unknownCount;

        private Integer unansweredCount;

        private BigDecimal scoreRate;
    }


    // ========================================
    // 단원별 약점 집계
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WeakUnit {

        private String subjectCode;

        private String subjectName;

        private String unitName;

        private Integer totalQuestionCount;

        private Integer correctCount;

        private Integer wrongCount;

        private Integer unknownCount;

        private Integer unansweredCount;

        private BigDecimal correctRate;
    }
}
