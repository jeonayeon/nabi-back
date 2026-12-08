package com.nabi.controller;

import org.springframework.context.annotation.Profile;

import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.SubmittedQuestionDto;
import com.nabi.dto.recognition.QuestionUpdateRequestDto;

import com.nabi.service.RecognitionUpdateService;

import lombok.RequiredArgsConstructor;

@Profile("upload-test")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class RecognitionUpdateController {

    private final RecognitionUpdateService
            recognitionUpdateService;


    // ========================================
    // 1. 인식 문항 수정 API
    // ========================================

    @PostMapping("/{submissionId}/questions/{questionId}")
    public ResponseEntity<SubmittedQuestionDto>
            updateQuestion(

        @PathVariable Long submissionId,

        @PathVariable Long questionId,

        @RequestBody QuestionUpdateRequestDto request

    ) {

        // 개발 단계 임시 회원 ID
        Long memberId = 1L;


        SubmittedQuestionDto result =
                recognitionUpdateService.updateQuestion(

                    memberId,

                    submissionId,

                    questionId,

                    request
                );


        return ResponseEntity.ok(result);
    }

}