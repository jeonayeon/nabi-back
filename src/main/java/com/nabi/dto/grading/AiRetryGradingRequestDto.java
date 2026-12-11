
package com.nabi.dto.grading;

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
public class AiRetryGradingRequestDto {

    // ========================================
    // 1. 대상 식별 정보
    // ========================================
    private Long wrongNoteId;

    private Long questionId;

    // ========================================
    // 2. 과목 및 문제 유형
    // ========================================
    private String subjectCode;

    private String questionType;

    // ========================================
    // 3. 문제 정보
    // ========================================
    private String questionText;

    private String passage;

    private String commonPassage;

    // ========================================
    // 4. 기존 채점 기준
    // ========================================
    private String correctAnswer;

    private String explanation;

    // ========================================
    // 5. 학생 재풀이 답안
    // ========================================
    private String studentAnswer;

    private String studentSolution;

}
