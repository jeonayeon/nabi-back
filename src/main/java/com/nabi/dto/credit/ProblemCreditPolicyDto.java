package com.nabi.dto.credit;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProblemCreditPolicyDto {

    // 현재 보유 크레딧
    private Integer remainingCredits;

    // 인식 기본 크레딧
    private Integer recognitionBaseCredits;

    // 인식 문항당 크레딧
    private Integer recognitionQuestionCredits;

    // 채점 기본 크레딧
    private Integer gradingBaseCredits;

    // 채점 문항당 크레딧
    private Integer gradingQuestionCredits;
}