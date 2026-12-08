package com.nabi.service;

import com.nabi.dto.recognition.RecognitionConfirmRequestDto;
import com.nabi.dto.recognition.RecognitionConfirmResponseDto;

public interface RecognitionConfirmService {

    // 인식 결과 최종 확인
    RecognitionConfirmResponseDto confirmRecognition(

        Long memberId,

        Long submissionId,

        RecognitionConfirmRequestDto request

    );

}