package com.nabi.service;

import com.nabi.dto.recognition.RecognitionRetryResponseDto;

public interface RecognitionRetryService {

    // 개별 문항 AI 재검사
    RecognitionRetryResponseDto retryQuestion(

        Long memberId,

        Long submissionId,

        Long questionId

    );

}