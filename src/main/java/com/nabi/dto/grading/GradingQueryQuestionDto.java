package com.nabi.dto.grading;

import java.math.BigDecimal;
import java.util.List;

import com.nabi.dto.recognition.AiChoiceDto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GradingQueryQuestionDto {

    // 문항 및 채점 결과 식별 정보
    private Long resultId;
    private Long questionId;
    private String questionNo;
    private Integer sortNo;
    private String questionType;

    // 문제 내용
    private String questionText;
    private String passage;
    private String commonPassage;
    private List<AiChoiceDto> choices;

    // 학생 제출 답안 및 풀이
    private String studentAnswer;
    private String studentSolution;

    // 채점 결과
    private Boolean isCorrect;
    private BigDecimal score;
    private String status;
    private String unitName;

    // 정답 공개 및 재풀이 상태
    private Boolean answerVisible;
    private Boolean canRetry;
    private Integer retryCount;
    private String latestRetryAnswer;
    private Integer maxRetryCount;
    
	// ========================================
	// 정답 및 해설 정보
	// ========================================
	private String correctAnswer;
	private String explanation;
	
	// ========================================
	// 오답노트 연동 정보
	// ========================================
	private Long wrongNoteId;
	private Boolean resolved;
	private String reasonType;
	private String errorAnalysis;
}