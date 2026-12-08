package com.nabi.controller;

import org.springframework.context.annotation.Profile;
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
import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;
import com.nabi.service.GradingService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequiredArgsConstructor
@Profile("upload-test")
@RequestMapping("/api/problems")
public class GradingController {

    private final GradingService gradingService;
    private final MemberRepository memberRepository;

    // ========================================
    // 1. AI 채점 요청
    // ========================================
    @PostMapping("/{submissionId}/grading")
    public ResponseEntity<GradingResponseDto> grade(
            @PathVariable("submissionId") Long submissionId,
            @RequestBody GradingRequestDto request,
            Authentication authentication
    ) {

        // 1-1. 로그인 여부 확인
        if (authentication == null
                || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        // 1-2. 실제 로그인 회원 조회
        Member member = memberRepository
                .findByLoginId(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "회원 정보를 확인할 수 없습니다."
                ));

        Long memberId = member.getMemberId();

        log.info(
                "AI 채점 API 요청: memberId={}, submissionId={}",
                memberId,
                submissionId
        );

        // 1-3. AI 채점 요청
        GradingResponseDto response = gradingService.grade(
                memberId,
                submissionId,
                request
        );

        return ResponseEntity.ok(response);
    }
}