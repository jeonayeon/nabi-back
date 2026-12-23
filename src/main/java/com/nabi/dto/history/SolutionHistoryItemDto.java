package com.nabi.dto.history;

import java.time.LocalDateTime;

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
public class SolutionHistoryItemDto {

    private String origin;

    // 채점 결과 ID
    private Long resultId;

    // 채점 시도 ID
    private Long attemptId;

    // 문제 제출 ID
    private Long submissionId;

    // 문항 ID
    private Long questionId;

    // 문항 번호
    private String questionNo;

    // 학습 유형 (내신 / 정시 / 일반)
    private String learningType;

    // 과목 코드
    private String subjectCode;

    // 과목명
    private String subjectName;

    // 단원명
    private String unitName;

    // 문제 내용 요약
    private String questionText;

    // 최초 채점 정오답 여부
    private Boolean isCorrect;

    // 학습 ID
    private Long studyId;

    // 플랜 ID
    private Long planId;

    // 플랜 유형
    private String planType;

    // 채점 완료 시각
    private LocalDateTime finishedAt;

}