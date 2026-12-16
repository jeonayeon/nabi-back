package com.nabi.dto.grade;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GradeAnalysisDto {

    // ========================================
    // 1. 응답 기본 정보
    // ========================================
    private Boolean success;

    private String gradeType;

    private String gradeTypeName;


    // ========================================
    // 2. 성적 요약
    // ========================================
    private Summary summary;


    // ========================================
    // 3. 성적 추이
    // ========================================
    private List<Trend> trends;


    // ========================================
    // 4. 시험별 성적
    // ========================================
    private List<ExamRow> examRows;


    private String message;


    // ========================================
    // 내부 DTO 1. 성적 요약
    // ========================================
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Summary {

        private Long examCount;

        private String latestExamName;

        private BigDecimal latestAverage;

        private String previousExamName;

        private BigDecimal previousAverage;

        private BigDecimal gradeChange;

        private BigDecimal totalAverage;

        private BigDecimal targetGrade;

        private BigDecimal targetGap;

        private Boolean targetAchieved;
    }


    // ========================================
    // 내부 DTO 2. 성적 추이
    // ========================================
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Trend {

        private Long examId;

        private String examName;

        private Integer schoolGrade;

        private Integer semester;

        private LocalDate examDate;

        private BigDecimal averageGrade;
    }


    // ========================================
    // 내부 DTO 3. 시험별 성적
    // ========================================
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExamRow {

        private Long examId;

        private String examName;

        private Integer schoolGrade;

        private Integer semester;

        private LocalDate examDate;

        private String examOrg;

        private BigDecimal averageGrade;

        private List<SubjectGrade> subjectGrades;
    }


    // ========================================
    // 내부 DTO 4. 과목별 상세 성적
    // ========================================
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SubjectGrade {

        private Long subjectScoreId;

        private String subjectCode;

        private String subjectName;

        private String subjectType;

        private String area;

        private String elective;

        private Integer credit;

        private BigDecimal rawScore;

        private BigDecimal subjectAverage;

        private Integer standardScore;

        private Integer percentile;

        private Integer grade;

        private String achievement;
    }
}