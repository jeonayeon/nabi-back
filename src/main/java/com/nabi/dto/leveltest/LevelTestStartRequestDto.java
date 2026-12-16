package com.nabi.dto.leveltest;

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
public class LevelTestStartRequestDto {

    // 응시 학년
    private Integer gradeLevel;

    // 선택 과목
    private List<String> subjects;

    // 학습 목표
    private String goal;

    // 과목별 학습 범위
    private Map<String, String> scopes;
}