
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

import com.nabi.dto.grading.GradingRequestDto;
import com.nabi.dto.grading.GradingResponseDto;

import com.nabi.service.GradingService;

import com.nabi.util.AuthenticatedMemberUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class GradingController {

    private final GradingService
            gradingService;

    private final AuthenticatedMemberUtil
            authenticatedMemberUtil;


    // ========================================
    // 1. AI 채점 요청
    // ========================================

    @PostMapping("/{submissionId}/grading")
    public ResponseEntity<GradingResponseDto> grade(

        @PathVariable("submissionId") Long submissionId,

        @RequestBody GradingRequestDto request,

        Authentication authentication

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


        // 1-3. 채점 요청 정보 로그
        log.info(
            "AI 채점 API 요청: memberId={}, submissionId={}",
            memberId,
            submissionId
        );


        // 1-4. AI 채점 요청
        GradingResponseDto response =
                gradingService.grade(

                    memberId,

                    submissionId,

                    request

                );


        // 1-5. 채점 결과 반환
        return ResponseEntity.ok(response);
    }
}
