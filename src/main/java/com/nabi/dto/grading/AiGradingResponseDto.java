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
public class AiGradingResponseDto {

    // AI 채점 처리 성공 여부
    private Boolean success;

    // 문제 제출 ID
    private Long submissionId;

    // 채점 시도 ID
    private Long attemptId;

    // 전체 채점 대상 문항 수
    private Integer questionCount;

    // 정답 문항 수
    private Integer correctCount;

    // 오답 문항 수
    private Integer incorrectCount;

    // 채점 불가 문항 수
    private Integer ungradableCount;

    // 채점 실패 문항 수
    private Integer failedCount;

    // 개별 문항별 채점 결과
    private List<AiGradingResultDto> results;

    // AI 토큰 사용량
    private AiGradingUsageDto usage;

}