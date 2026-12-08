package com.nabi.dto.grading;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiGradingRequestDto {

    // 문제 제출 ID
    private Long submissionId;

    // 채점 시도 ID
    private Long attemptId;

    // 과목 코드
    private String subjectCode;

    // 전체 채점 대상 문항
    private List<AiGradingQuestionDto> questions;

}