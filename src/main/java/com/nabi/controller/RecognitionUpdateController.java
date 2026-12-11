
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

import com.nabi.dto.SubmittedQuestionDto;
import com.nabi.dto.recognition.QuestionUpdateRequestDto;

import com.nabi.service.RecognitionUpdateService;

import com.nabi.util.AuthenticatedMemberUtil;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class RecognitionUpdateController {

    private final RecognitionUpdateService
            recognitionUpdateService;

    private final AuthenticatedMemberUtil
            authenticatedMemberUtil;


    // ========================================
    // 1. 인식 문항 수정 API
    // ========================================

    @PostMapping("/{submissionId}/questions/{questionId}")
    public ResponseEntity<SubmittedQuestionDto>
            updateQuestion(

        Authentication authentication,

        @PathVariable Long submissionId,

        @PathVariable Long questionId,

        @RequestBody QuestionUpdateRequestDto request

    ) {

        // 1-1. 실제 로그인 회원 ID 조회
        Long memberId =
                authenticatedMemberUtil
                    .getMemberId(authentication);


        // 1-2. 제출 및 문항 ID 검증
        if (
            submissionId == null
            || submissionId <= 0
            || questionId == null
            || questionId <= 0
        ) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "제출 또는 문항 ID가 올바르지 않습니다."
            );
        }


        // 1-3. 인식 문항 수정
        SubmittedQuestionDto result =
                recognitionUpdateService.updateQuestion(

                    memberId,

                    submissionId,

                    questionId,

                    request

                );


        // 1-4. 수정 결과 반환
        return ResponseEntity.ok(result);
    }

}
