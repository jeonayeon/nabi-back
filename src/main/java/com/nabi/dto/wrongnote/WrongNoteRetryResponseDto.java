package com.nabi.dto.wrongnote;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WrongNoteRetryResponseDto {

    // ========================================
    // 1. 재풀이 처리 성공 여부
    // ========================================
    private Boolean success;

    // ========================================
    // 2. 대상 오답노트 ID
    // ========================================
    private Long wrongNoteId;

    // ========================================
    // 3. 문제 유형
    // ========================================
    private String questionType;

    // ========================================
    // 4. 재풀이 채점 결과
    // ========================================
    private Boolean isCorrect;

    // ========================================
    // 5. 재풀이 횟수
    // ========================================
    private Integer retryCount;

    private Integer maxRetryCount;

    private Integer remainingRetryCount;

    // ========================================
    // 6. 오답노트 상태
    // ========================================
    private String status;

    private Boolean resolved;

    private Boolean canRetry;

    // ========================================
    // 7. 정답 및 해설 정보
    // ========================================
    private Boolean answerVisible;

    private String correctAnswer;

    private String explanation;

    // ========================================
    // 8. 재풀이 채점 피드백
    // ========================================
    private String feedback;

    // ========================================
    // 9. 처리 결과 메시지
    // ========================================
    private String message;

}