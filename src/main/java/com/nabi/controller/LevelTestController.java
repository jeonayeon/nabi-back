package com.nabi.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.LevelTestStatusResponseDto;
import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;
import com.nabi.service.LevelTestService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/level-test")
@RequiredArgsConstructor
public class LevelTestController {

    // ========================================
    // 1. Service 및 Repository
    // ========================================
    private final LevelTestService levelTestService;

    private final MemberRepository memberRepository;

    // ========================================
    // 2. 레벨테스트 응시 완료 여부 조회
    // ========================================
    @GetMapping("/status")
    public ResponseEntity<LevelTestStatusResponseDto>
            getLevelTestStatus(
                    Authentication authentication
            ) {

        Long memberId = getAuthenticatedMemberId(
                authentication
        );

        LevelTestStatusResponseDto response =
                levelTestService.getLevelTestStatus(
                        memberId
                );

        return ResponseEntity.ok(response);
    }

    // ========================================
    // 3. 로그인 회원 ID 조회
    // ========================================
    private Long getAuthenticatedMemberId(
            Authentication authentication
    ) {

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication
                    instanceof AnonymousAuthenticationToken) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        String loginId = authentication.getName();

        Member member = memberRepository
                .findByLoginId(loginId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "회원 정보를 확인할 수 없습니다."
                        )
                );

        return member.getMemberId();
    }

}