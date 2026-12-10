package com.nabi.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation.AuthenticationPrincipal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.weakness.WeaknessResponseDto;
import com.nabi.service.WeaknessService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/weakness")
public class WeaknessController {

    private final WeaknessService weaknessService;


    // ========================================
    // 회원별 약점 분석 조회
    // ========================================

    @GetMapping
    public ResponseEntity<WeaknessResponseDto> getWeakness(

        @AuthenticationPrincipal
        PrincipalDetails principal

    ) {

        if (
            principal == null ||
            principal.getMember() == null
        ) {

            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "로그인 필요"
            );

        }

        Long memberId =
            principal.getMember().getMemberId();

        return ResponseEntity.ok(

            weaknessService.getWeakness(
                memberId
            )

        );

    }

}