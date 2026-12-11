
package com.nabi.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.recognition.RecognitionRetryRequestDto;
import com.nabi.dto.recognition.RecognitionRetryResponseDto;

import com.nabi.service.RecognitionRetryService;

import com.nabi.util.AuthenticatedMemberUtil;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class RecognitionRetryController {

    private final RecognitionRetryService
            recognitionRetryService;

    private final AuthenticatedMemberUtil
            authenticatedMemberUtil;


    // ========================================
    // 1. 개별 문항 AI 재검사 API
    // ========================================

    @PostMapping("/{submissionId}/recognition/retry")
    public ResponseEntity<RecognitionRetryResponseDto>
            retryQuestion(

        Authentication authentication,

        @PathVariable Long submissionId,

        @RequestBody RecognitionRetryRequestDto request

    ) {

        // 1-1. 실제 로그인 회원 ID 조회
        Long memberId =
                authenticatedMemberUtil
                    .getMemberId(authentication);


        // 1-2. 제출 ID 검증
        if (submissionId == null || submissionId <= 0) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "제출 ID가 올바르지 않습니다."
            );
        }


        // 1-3. 재검사 요청 문항 검증
        if (
            request == null
            || request.getQuestionId() == null
            || request.getQuestionId() <= 0
        ) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "재검사할 문항 ID가 올바르지 않습니다."
            );
        }


        // 1-4. 개별 문항 AI 재검사
        RecognitionRetryResponseDto result =
                recognitionRetryService.retryQuestion(

                    memberId,

                    submissionId,

                    request.getQuestionId()

                );


        // 1-5. 재검사 결과 반환
        return ResponseEntity.ok(result);
    }

}
