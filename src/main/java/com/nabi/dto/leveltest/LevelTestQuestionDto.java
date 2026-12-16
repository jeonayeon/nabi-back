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
public class LevelTestQuestionDto {

    private Long sessionQuestionId;

    private Long questionId;

    private Integer questionOrder;

    private String subjectCode;

    private String subjectName;

    private String unitName;

    private String title;

    private String passage;

    private String questionText;

    private String questionType;

    private List<Choice> choices;

    // 기존에 저장한 학생 답안
    private String studentAnswer;

    private Boolean answered;

    private Boolean unknown;


    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Choice {

        private String value;

        private String text;
    }
}