package com.nabi.controller;

import org.springframework.context.annotation.Profile;
import org.springframework.core.io.Resource;

import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.recognition.RecognitionStatusDto;
import com.nabi.dto.recognition.RecognitionResultDto;

import com.nabi.service.RecognitionQueryService;

import lombok.RequiredArgsConstructor;

@Profile("upload-test")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class RecognitionQueryController {

    private final RecognitionQueryService recognitionQueryService;


    // ========================================
    // 1. 인식 작업 상태 조회
    // ========================================

    @GetMapping("/{submissionId}/recognition/status")
    public ResponseEntity<RecognitionStatusDto>
            getRecognitionStatus(

        @PathVariable Long submissionId

    ) {

        // 개발 단계 임시 회원 ID
        Long memberId = 1L;

        RecognitionStatusDto result =
                recognitionQueryService
                    .getRecognitionStatus(
                        memberId,
                        submissionId
                    );

        return ResponseEntity.ok(result);
    }


    // ========================================
    // 2. 인식 결과 조회
    // ========================================

    @GetMapping("/{submissionId}/recognition")
    public ResponseEntity<RecognitionResultDto>
            getRecognitionResult(

        @PathVariable Long submissionId

    ) {

        // 개발 단계 임시 회원 ID
        Long memberId = 1L;

        RecognitionResultDto result =
                recognitionQueryService
                    .getRecognitionResult(
                        memberId,
                        submissionId
                    );

        return ResponseEntity.ok(result);
    }


    // ========================================
    // 3. 원본 파일 조회
    // ========================================

    @GetMapping("/files/{fileId}")
    public ResponseEntity<Resource> getOriginalFile(

        @PathVariable Long fileId

    ) {

        // 개발 단계 임시 회원 ID
        Long memberId = 1L;

        return recognitionQueryService
            .getOriginalFile(
                memberId,
                fileId
            );
    }

}