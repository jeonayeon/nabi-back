
package com.nabi.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.wrongnote.WrongNoteDetailDto;
import com.nabi.dto.wrongnote.WrongNoteListResponseDto;
import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;
import com.nabi.service.WrongNoteQueryService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/wrong-notes")
@RequiredArgsConstructor
public class WrongNoteQueryController {

    private final WrongNoteQueryService wrongNoteQueryService;
    private final MemberRepository memberRepository;

    // ========================================
    // 1. 오답노트 목록 조회
    // ========================================
    @GetMapping
    public ResponseEntity<WrongNoteListResponseDto> getWrongNotes(

            Authentication authentication,

            @RequestParam(name = "keyword", required = false)
            String keyword,

            @RequestParam(name = "subjectCode", required = false)
            String subjectCode,

            @RequestParam(name = "learningType", required = false)
            String learningType,

            @RequestParam(name = "status", required = false)
            String status,

            @RequestParam(name = "page", defaultValue = "0")
            int page,

            @RequestParam(name = "size", defaultValue = "9")
            int size
            ) {

        // 1-1. 로그인 회원 ID 조회
        Long memberId = getMemberId(authentication);

        // 1-2. 오답노트 목록 및 통계 페이징 조회
        WrongNoteListResponseDto response =
                wrongNoteQueryService.getWrongNotes(
                        memberId,
                        keyword,
                        subjectCode,
                        learningType,
                        status,
                        page,
                        size
                );

        return ResponseEntity.ok(response);
    }

    // ========================================
    // 2. 오답노트 상세 조회
    // ========================================
    @GetMapping("/{wrongNoteId}")
    public ResponseEntity<WrongNoteDetailDto> getWrongNoteDetail(

            Authentication authentication,

            @PathVariable("wrongNoteId")
            Long wrongNoteId
    ) {

        // 2-1. 로그인 회원 ID 조회
        Long memberId = getMemberId(authentication);

        // 2-2. 회원 소유 오답노트 상세 조회
        WrongNoteDetailDto response =
                wrongNoteQueryService.getWrongNoteDetail(
                        memberId,
                        wrongNoteId
                );

        return ResponseEntity.ok(response);
    }

    // ========================================
    // 3. JWT 인증 기반 회원 ID 조회
    // ========================================
    private Long getMemberId(Authentication authentication) {

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || authentication.getName() == null
                || authentication.getName().isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "로그인이 필요합니다."
            );
        }

        String loginId = authentication.getName();

        Member member = memberRepository
                .findByLoginId(loginId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "회원 정보를 확인할 수 없습니다."
                ));

        return member.getMemberId();
    }
}
