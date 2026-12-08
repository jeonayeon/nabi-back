package com.nabi.dto.grading;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GradingQueryResponseDto {

    // 제출 및 채점 식별 정보
    private Long submissionId;
    private Long attemptId;
    private Long studyId;

    // 문제풀이 분류 정보
    private String subjectCode;
    private String learningType;
    private String inputType;

    // 채점 상태
    private Boolean success;
    private String status;

    // 채점 결과 집계
    private Integer questionCount;
    private Integer gradedCount;
    private Integer correctCount;
    private Integer incorrectCount;
    private Integer ungradableCount;

    // 정답률
    private BigDecimal accuracy;

    // 채점 시간
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private Long elapsedSeconds;

    // 개별 문항별 채점 결과
    private List<GradingQueryQuestionDto> questions;

    // 처리 메시지
    private String message;

}