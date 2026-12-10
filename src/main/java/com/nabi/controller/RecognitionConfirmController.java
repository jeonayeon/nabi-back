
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

import com.nabi.dto.recognition.RecognitionConfirmRequestDto;
import com.nabi.dto.recognition.RecognitionConfirmResponseDto;

import com.nabi.service.RecognitionConfirmService;

import com.nabi.util.AuthenticatedMemberUtil;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class RecognitionConfirmController {

    private final RecognitionConfirmService
            recognitionConfirmService;

    private final AuthenticatedMemberUtil
            authenticatedMemberUtil;


    // ========================================
    // 1. 인식 결과 최종 확인 API
    // ========================================

    @PostMapping("/{submissionId}/recognition/confirm")
    public ResponseEntity<RecognitionConfirmResponseDto>
            confirmRecognition(

        Authentication authentication,

        @PathVariable Long submissionId,

        @RequestBody RecognitionConfirmRequestDto request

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


        // 1-3. 인식 결과 최종 확인 처리
        RecognitionConfirmResponseDto result =
                recognitionConfirmService.confirmRecognition(

                    memberId,

                    submissionId,

                    request

                );


        // 1-4. 최종 확인 결과 반환
        return ResponseEntity.ok(result);
    }

}
