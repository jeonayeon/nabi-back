
package com.nabi.dto.wrongnote;

import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nabi.dto.recognition.AiChoiceDto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WrongNoteDetailDto {

    // ========================================
    // 1. 응답 및 식별 정보
    // ========================================
    private Boolean success;

    private Long wrongNoteId;
    private Long gradingResultId;
    private Long submissionId;
    private Long questionId;

    // ========================================
    // 2. 문항 기본 정보
    // ========================================
    private String questionNo;
    private String questionType;
    private String title;

    private String subjectCode;
    private String unitName;
    private String learningType;

    // ========================================
    // 3. 문제 및 지문
    // ========================================
    private String questionText;
    private String passage;
    private String commonPassage;

    // ========================================
    // 4. 객관식 보기
    // ========================================
    private List<AiChoiceDto> choices;

    // ========================================
    // 5. 최초 학생 답안 및 풀이
    // ========================================
    private String originalAnswer;
    private String studentSolution;

    // ========================================
    // 6. 정답 및 오답 분석
    // 공개 조건 충족 시에만 반환
    // ========================================
    private String correctAnswer;
    private String explanation;
    private String reasonType;
    private String errorAnalysis;

    // ========================================
    // 7. 재풀이 및 해결 상태
    // ========================================
    private Integer retryCount;
    private Integer maxRetryCount;

    private String status;
    private Boolean resolved;
    private Boolean answerVisible;
    private Boolean canRetry;

    // ========================================
    // 8. 날짜 정보
    // ========================================
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // ========================================
    // 9. 응답 메시지
    // ========================================
    private String message;
}
