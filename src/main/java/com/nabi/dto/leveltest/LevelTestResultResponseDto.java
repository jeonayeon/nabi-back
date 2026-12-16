
package com.nabi.dto.leveltest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.nabi.dto.leveltest.LevelTestAnalysisResponseDto.AnalysisResult;
import com.nabi.dto.leveltest.LevelTestSubmitResponseDto.ScoreSummary;
import com.nabi.dto.leveltest.LevelTestSubmitResponseDto.WeakUnit;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LevelTestResultResponseDto {

    private Boolean success;

    private Long sessionId;

    private String status;

    // ========================================
    // 1. 응시 기본 정보
    // ========================================

    private Integer gradeLevel;

    private String gradeName;

    private String goal;

    private String goalName;

    private List<String> subjects;

    private List<String> subjectNames;

    private Map<String, String> scopes;


    // ========================================
    // 2. 시험 시간 정보
    // ========================================

    private Integer timeLimitMinutes;

    private Integer remainingSeconds;

    private Integer elapsedSeconds;

    private LocalDateTime startedAt;

    private LocalDateTime submittedAt;

    private LocalDateTime analyzedAt;

    private LocalDateTime completedAt;


    // ========================================
    // 3. 기존 Java 채점 결과
    // ========================================

    private ScoreSummary score;


    // ========================================
    // 4. 전체 단원별 성취도
    // ========================================

    private List<UnitResult> unitResults;


    // ========================================
    // 5. 문항별 채점 결과
    // ========================================

    private List<QuestionResult> questionResults;


    // ========================================
    // 6. 기존 약점 단원
    // ========================================

    private List<WeakUnit> weakUnits;


    // ========================================
    // 7. 기존 AI 종합 학습 분석
    // ========================================

    private AnalysisResult analysis;

    private String message;


    // ========================================
    // 전체 단원별 성취도 DTO
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UnitResult {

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


    // ========================================
    // 문항별 채점 결과 DTO
    // ========================================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuestionResult {

        private Long sessionQuestionId;

        private Long questionId;

        private Integer questionOrder;

        private String subjectCode;

        private String subjectName;

        private String unitName;

        private Integer difficulty;

        private String answerStatus;

        private String studentAnswer;

        private Boolean isCorrect;

        private BigDecimal score;
    }
}
