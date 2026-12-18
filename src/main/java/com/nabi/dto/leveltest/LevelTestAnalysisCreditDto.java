package com.nabi.dto.leveltest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LevelTestAnalysisCreditDto {

    private Boolean success;

    // 회원당 최초 무료 분석 가능 여부
    private Boolean firstAnalysisFree;

    // 일반 AI 분석 차감 정책
    private Integer paidAnalysisCredits;

    // 현재 요청 기준 예상 필요 크레딧
    private Integer requiredCredits;

    // 해당 시험의 기존 분석 완료 여부
    private Boolean analysisCompleted;

    // 회원의 AI 분석 진행 여부
    private Boolean analysisInProgress;

    private String message;
}