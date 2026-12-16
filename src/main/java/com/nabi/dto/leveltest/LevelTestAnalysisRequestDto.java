
package com.nabi.dto.leveltest;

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
public class LevelTestAnalysisRequestDto {

    private Long sessionId;

    private Integer gradeLevel;

    private String gradeName;

    private String goal;

    private List<String> subjects;

    private Integer totalQuestionCount;

    private Integer correctCount;

    private Integer wrongCount;

    private Integer answeredCount;

    private Integer unknownCount;

    private Integer unansweredCount;

    private BigDecimal scoreRate;

    private List<QuestionResult> questions;


    // ========================================
    // 문항별 채점 정보
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuestionResult {

        private Integer questionOrder;

        private String subjectCode;

        private String subjectName;

        private String unitName;

        private Integer difficulty;

        private String answerStatus;
    }
}
