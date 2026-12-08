
package com.nabi.dto.wrongnote;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WrongNoteListItemDto {

    // ========================================
    // 1. 오답노트 식별 정보
    // ========================================
    private Long wrongNoteId;
    private Long gradingResultId;
    private Long submissionId;
    private Long questionId;

    // ========================================
    // 2. 문항 및 학습 정보
    // ========================================
    private String questionNo;
    private String title;
    private String questionText;
    private String subjectCode;
    private String unitName;
    private String learningType;

    // ========================================
    // 3. 오답 관리 정보
    // ========================================
    private String status;
    private String reasonType;

    private Integer retryCount;
    private Integer maxRetryCount;

    private Boolean resolved;
    private Boolean answerVisible;
    private Boolean canRetry;

    // ========================================
    // 4. 날짜 정보
    // ========================================
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
