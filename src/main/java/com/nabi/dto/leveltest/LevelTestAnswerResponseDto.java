package com.nabi.dto.leveltest;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LevelTestAnswerResponseDto {

    private Boolean success;

    // 저장 정보
    private Long answerId;
    private Long sessionId;
    private Long sessionQuestionId;
    private Integer questionOrder;

    // 학생 답안
    private String studentAnswer;
    private Boolean answered;
    private Boolean unknown;
    private LocalDateTime answeredAt;

    // 전체 응시 진행 정보
    private Integer totalQuestionCount;
    private Integer answeredCount;
    private Integer unknownCount;
    private Integer unansweredCount;
    private Integer progressRate;

    private String message;
}