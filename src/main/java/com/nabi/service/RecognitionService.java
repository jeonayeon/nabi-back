package com.nabi.service;

public interface RecognitionService {

    // AI 문제 인식 작업 실행
    void recognizeSubmission(
        Long jobId,
        int maxQuestions
    );

}