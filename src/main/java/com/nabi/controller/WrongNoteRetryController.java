
package com.nabi.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.wrongnote.WrongNoteRetryRequestDto;
import com.nabi.dto.wrongnote.WrongNoteRetryResponseDto;

import com.nabi.entity.Member;

import com.nabi.repository.MemberRepository;

import com.nabi.service.WrongNoteRetryService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/wrong-notes")
public class WrongNoteRetryController {

    private final WrongNoteRetryService wrongNoteRetryService;

    private final MemberRepository memberRepository;

    // ========================================
    // 1. 오답노트 재풀이 및 채점
    // ========================================
    @PostMapping("/{wrongNoteId}/retry")
    public ResponseEntity<WrongNoteRetryResponseDto> retry(

            @PathVariable("wrongNoteId") Long wrongNoteId,

            @RequestBody WrongNoteRetryRequestDto request,

            Authentication authentication

    ) {

        // 1-1. JWT 인증 회원 ID 조회
        Long memberId = getAuthenticatedMemberId(
                authentication
        );

        // 1-2. 재풀이 요청 로그
        log.info(
                "오답노트 재풀이 요청: "
                + "memberId={}, wrongNoteId={}",

                memberId,
                wrongNoteId
        );

        // 1-3. 재풀이 채점 요청
        WrongNoteRetryResponseDto response =
                wrongNoteRetryService.retry(

                        memberId,

                        wrongNoteId,

                        request
                );

        // 1-4. 재풀이 채점 결과 로그
        log.info(
                "오답노트 재풀이 완료: "
                + "memberId={}, wrongNoteId={}, "
                + "isCorrect={}, retryCount={}, status={}",

                memberId,
                wrongNoteId,
                response.getIsCorrect(),
                response.getRetryCount(),
                response.getStatus()
        );

        // 1-5. 최종 응답 반환
        return ResponseEntity.ok(response);
    }

    // ========================================
    // 2. JWT 인증 회원 ID 조회
    // ========================================
    private Long getAuthenticatedMemberId(
            Authentication authentication
    ) {

        // 2-1. 회원 인증 여부 확인
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication
                    instanceof AnonymousAuthenticationToken) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 인증이 필요합니다."
            );
        }

        // 2-2. 로그인 ID 조회
        String loginId = authentication.getName();

        if (loginId == null || loginId.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 인증 정보가 올바르지 않습니다."
            );
        }

        // 2-3. 로그인 ID를 통해 회원 조회
        Member member = memberRepository
                .findByLoginId(loginId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "인증된 회원 정보를 찾을 수 없습니다."
                        )
                );

        // 2-4. 회원 ID 반환
        return member.getMemberId();
    }
}
