package com.nabi.dto.recognition;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuestionUpdateRequestDto {

    // 수정된 문제 내용
    private String questionText;

    // 수정된 지문
    private String passage;

    // 수정된 객관식 보기
    private List<AiChoiceDto> choices;

    // 수정된 학생 답안
    private String studentAnswer;

    // 수정된 학생 풀이 과정
    private String studentSolution;

}