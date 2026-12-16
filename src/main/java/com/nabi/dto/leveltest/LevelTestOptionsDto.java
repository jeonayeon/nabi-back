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
public class LevelTestOptionsDto {

    private Boolean success;

    private List<GradeOption> gradeOptions;

    private List<Option> subjectOptions;

    private List<Option> goalOptions;

    private List<Option> scopeOptions;

    private Integer questionsPerSubject;

    private Integer estimatedMinutesMin;

    private Integer estimatedMinutesMax;


    // 학년 선택지
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GradeOption {

        private Integer gradeLevel;

        private String label;
    }


    // 공통 선택지
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Option {

        private String code;

        private String label;
    }
}