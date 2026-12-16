package com.nabi.dto.leveltest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LevelTestAnswerRequestDto {

    // 학생이 선택한 답안 (1~5 또는 UNKNOWN)
    private String studentAnswer;
}