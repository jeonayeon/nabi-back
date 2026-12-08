package com.nabi.service;

import org.springframework.http.ResponseEntity;
import org.springframework.core.io.Resource;

import com.nabi.dto.recognition.RecognitionStatusDto;
import com.nabi.dto.recognition.RecognitionResultDto;

public interface RecognitionQueryService {

    // 인식 작업 상태 조회
    RecognitionStatusDto getRecognitionStatus(
        Long memberId,
        Long submissionId
    );

    // 인식 결과 조회
    RecognitionResultDto getRecognitionResult(
        Long memberId,
        Long submissionId
    );

    // 원본 파일 조회
    ResponseEntity<Resource> getOriginalFile(
        Long memberId,
        Long fileId
    );

}