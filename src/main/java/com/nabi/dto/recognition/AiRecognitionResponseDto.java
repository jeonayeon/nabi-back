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
public class AiRecognitionResponseDto {

    private Boolean success;           // 인식 성공 여부

    private Integer questionCount;     // 실제 인식 문항 수

    private Integer reviewCount;       // 확인 필요 문항 수

    private List<AiRecognizedQuestionDto> questions;

    private AiUsageDto usage;          // API 사용량

}