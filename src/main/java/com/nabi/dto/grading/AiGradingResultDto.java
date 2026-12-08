package com.nabi.dto.grading;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiGradingResultDto {

    // 제출 문항 ID
    private Long questionId;

    // 문항별 채점 상태
    private String status;

    // AI가 도출한 정답
    private String correctAnswer;

    // 정오답 여부
    private Boolean isCorrect;

    // 문항별 점수
    private BigDecimal score;

    // 정답 및 상세 해설
    private String explanation;

    // 학생 답안 및 풀이 피드백
    private String feedback;

    // 학습 단원명
    private String unitName;

    // 오답 원인 유형
    private String reasonType;

    // 오답 원인 상세 분석
    private String errorAnalysis;

    // 채점 실패 또는 채점 불가 사유
    private String failureReason;

}