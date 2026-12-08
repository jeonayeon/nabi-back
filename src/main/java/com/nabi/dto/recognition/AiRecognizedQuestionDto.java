package com.nabi.dto.recognition;

import java.math.BigDecimal;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiRecognizedQuestionDto {

    private String questionNo;          // 원본 문제 번호

    private Integer sortNo;             // 문항 정렬 순서

    private String parentQuestionNo;    // 상위 문제 번호

    private String questionType;        // 문제 유형

    private String passage;             // 공통 지문

    private String questionText;        // 문제 내용

    private List<AiChoiceDto> choices;  // 객관식 보기

    private String studentAnswer;       // 학생 최종 답안

    private String answerStatus;        // 답안 인식 상태

    private String studentSolution;     // 학생 풀이 과정

    private String solutionStatus;      // 풀이 인식 상태

    private String unitName;            // 학습 단원명

    private AiImageRegionDto imageRegion; // 원본 문항 위치

    private BigDecimal recognitionConfidence; // 인식 신뢰도

    private Boolean needsReview;        // 확인 필요 여부

    private String reviewReason;        // 확인 필요 사유

    private String answerFailureType;

    private String solutionFailureType;
}