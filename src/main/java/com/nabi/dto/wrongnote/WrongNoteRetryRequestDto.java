package com.nabi.dto.wrongnote;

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
public class WrongNoteRetryRequestDto {

    // ========================================
    // 1. 학생 재풀이 답안
    // ========================================
    private String studentAnswer;

    // ========================================
    // 2. 학생 재풀이 과정
    // ========================================
    private String studentSolution;

    // ========================================
    // 3. 제출 전 재풀이 횟수
    // ========================================
    private Integer expectedRetryCount;

}