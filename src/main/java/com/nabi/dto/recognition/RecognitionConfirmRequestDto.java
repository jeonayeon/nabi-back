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
public class RecognitionConfirmRequestDto {

    // 전체 최종 확인 문항 ID 목록
    private List<Long> confirmedQuestionIds;

    // 인식 불확실 내용을 사용자가 직접 확인한 문항 ID 목록
    private List<Long> acknowledgedQuestionIds;

}