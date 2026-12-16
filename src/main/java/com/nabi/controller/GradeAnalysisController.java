package com.nabi.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.AnonymousAuthenticationToken;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.grade.GradeAnalysisDto;
import com.nabi.entity.Member;
import com.nabi.repository.MemberRepository;
import com.nabi.service.GradeAnalysisService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/records/grades")
public class GradeAnalysisController {

    private final GradeAnalysisService gradeAnalysisService;

    private final MemberRepository memberRepository;


    // ========================================
    // 1. 내신·모의고사 성적 분석 조회
    // ========================================
    @GetMapping
    public ResponseEntity<GradeAnalysisDto> getGradeAnalysis(

            @RequestParam(
                value = "gradeType",
                defaultValue = "SCHOOL"
            )
            String gradeType,

            Authentication authentication

    ) {

        // 1-1. 로그인 회원 ID 확인
        Long memberId =
            getAuthenticatedMemberId(authentication);


        // 1-2. 성적 분석 조회
        GradeAnalysisDto response =
            gradeAnalysisService.getGradeAnalysis(
                memberId,
                gradeType
            );


        // 1-3. 응답 반환
        return ResponseEntity.ok(response);
    }


    // ========================================
    // 2. JWT 인증 회원 ID 조회
    // ========================================
    private Long getAuthenticatedMemberId(
            Authentication authentication
    ) {

        // 2-1. 로그인 여부 확인
        if (
            authentication == null
            || !authentication.isAuthenticated()
            || authentication instanceof AnonymousAuthenticationToken
        ) {

            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "로그인이 필요합니다."
            );
        }


        // 2-2. 로그인 ID 조회
        String loginId =
            authentication.getName();


        // 2-3. 회원 정보 조회
        Member member = memberRepository

            .findByLoginId(loginId)

            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 정보를 확인할 수 없습니다."
                )
            );


        // 2-4. 회원 ID 반환
        return member.getMemberId();
    }
}