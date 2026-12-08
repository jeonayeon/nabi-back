package com.nabi.dto.recognition;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecognitionFileResultDto {

    // 원본 파일 ID
    private Long fileId;

    // AI 인식 결과
    private AiRecognitionResponseDto recognitionResult;

}