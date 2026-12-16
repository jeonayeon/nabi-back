package com.nabi.dto.leveltest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LevelTestGenerateRequestDto {

    private Integer gradeLevel;

    private String gradeName;

    private String subjectCode;

    private String subjectName;

    private String goal;

    private String scope;

    private Integer questionCount;

    private String questionType;

    private Integer choiceCount;
}