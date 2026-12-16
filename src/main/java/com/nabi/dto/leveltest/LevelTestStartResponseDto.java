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
public class LevelTestStartResponseDto {

    private Boolean success;

    private Long sessionId;

    private Integer gradeLevel;

    private List<String> subjects;

    private Integer questionsPerSubject;

    private Integer totalQuestionCount;

    private String status;

    private String message;
}