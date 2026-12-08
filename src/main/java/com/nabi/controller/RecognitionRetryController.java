package com.nabi.controller;

import org.springframework.context.annotation.Profile;

import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.recognition.RecognitionRetryRequestDto;
import com.nabi.dto.recognition.RecognitionRetryResponseDto;

import com.nabi.service.RecognitionRetryService;

import lombok.RequiredArgsConstructor;

@Profile("upload-test")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class RecognitionRetryController {

    private final RecognitionRetryService
            recognitionRetryService;


    // ========================================
    // 개별 문항 AI 재검사 API
    // ========================================

    @PostMapping("/{submissionId}/recognition/retry")
    public ResponseEntity<RecognitionRetryResponseDto>
            retryQuestion(

        @PathVariable Long submissionId,

        @RequestBody RecognitionRetryRequestDto request

    ) {

        // 개발 단계 임시 회원 ID
        Long memberId = 1L;


        RecognitionRetryResponseDto result =
                recognitionRetryService.retryQuestion(

                    memberId,

                    submissionId,

                    request.getQuestionId()

                );


        return ResponseEntity.ok(result);
    }

}