package com.nabi.dto.grading;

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
public class AiGradingQuestionDto {

    // 제출 문항 ID
    private Long questionId;

    // 문제 번호
    private String questionNo;

    // 문항 유형
    private String questionType;

    // 개별 지문
    private String passage;

    // 상위 공통 지문
    private String commonPassage;

    // 문제 내용
    private String questionText;

    // 객관식 보기
    private List<AiChoiceDto> choices;

    // 학생 답안
    private String studentAnswer;

    // 학생 풀이 과정
    private String studentSolution;

    // 답안 인식 상태
    private String answerStatus;

    // 답안 인식 실패 원인
    private String answerFailureType;

    // 풀이 과정 인식 상태
    private String solutionStatus;

    // 학습 단원명
    private String unitName;

    // 사용자 최종 확인 여부
    private Boolean reviewed;

}