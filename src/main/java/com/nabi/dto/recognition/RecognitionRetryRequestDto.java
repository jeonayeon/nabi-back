package com.nabi.dto.recognition;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecognitionRetryRequestDto {

    // 재검사 대상 문항 ID
    private Long questionId;

}