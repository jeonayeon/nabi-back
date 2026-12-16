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
public class LevelTestGenerateResponseDto {

    private Boolean success;

    private String subjectCode;

    private Integer gradeLevel;

    private Integer questionCount;

    private List<GeneratedQuestion> questions;

    private String message;


    // ========================================
    // LLM 생성 문항
    // ========================================
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GeneratedQuestion {

        private String unitName;

        private String title;

        private String passage;

        private String questionText;

        private String questionType;

        private Integer difficulty;

        private List<Choice> choices;

        private String correctAnswer;

        private String explanation;

        private String hint1;

        private String hint2;

        private String hint3;
    }


    // ========================================
    // 객관식 선택지
    // ========================================
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Choice {

        private String value;

        private String text;
    }
}