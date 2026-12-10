
package com.nabi.dto.recognition;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiTextRecognitionRequestDto {

    // 직접 입력한 문제 및 학생 답안 원본
    private String problemText;

    // 과목 코드 (KOR / ENG / MATH)
    private String subjectCode;

    // 최대 인식 가능 문항 수
    private Integer maxQuestions;

}
