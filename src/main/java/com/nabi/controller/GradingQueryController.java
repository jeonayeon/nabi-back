package com.nabi.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.grading.GradingQueryResponseDto;
import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;
import com.nabi.service.GradingQueryService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class GradingQueryController {

    private final GradingQueryService gradingQueryService;
    private final MemberRepository memberRepository;

    // ========================================
    // 1. 채점 결과 조회
    // ========================================
    @GetMapping("/{submissionId}/grading/result")
    public ResponseEntity<GradingQueryResponseDto> getGradingResult(
            @PathVariable("submissionId") Long submissionId,
            Authentication authentication
    ) {

        if (authentication == null
                || !authentication.isAuthenticated()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        // JWT 인증된 회원의 로그인 ID
        String loginId = authentication.getName();

        Member member = memberRepository
                .findByLoginId(loginId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "회원 정보를 확인할 수 없습니다."
                ));

        GradingQueryResponseDto response =
                gradingQueryService.getGradingResult(
                        member.getMemberId(),
                        submissionId
                );

        return ResponseEntity.ok(response);
    }

}