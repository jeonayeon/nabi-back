package com.nabi.controller;

import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.recognition.RecognitionConfirmRequestDto;
import com.nabi.dto.recognition.RecognitionConfirmResponseDto;

import com.nabi.service.RecognitionConfirmService;

import lombok.RequiredArgsConstructor;

@Profile("upload-test")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class RecognitionConfirmController {

    private final RecognitionConfirmService
            recognitionConfirmService;


    // ========================================
    // 인식 결과 최종 확인 API
    // ========================================

    @PostMapping("/{submissionId}/recognition/confirm")
    public ResponseEntity<RecognitionConfirmResponseDto>
            confirmRecognition(

        @PathVariable Long submissionId,

        @RequestBody RecognitionConfirmRequestDto request

    ) {

        // 개발 단계 임시 회원 ID
        Long memberId = 1L;


        // 인식 결과 최종 확인 처리
        RecognitionConfirmResponseDto result =
                recognitionConfirmService.confirmRecognition(

                    memberId,

                    submissionId,

                    request

                );


        // 최종 확인 결과 반환
        return ResponseEntity.ok(result);
    }

}