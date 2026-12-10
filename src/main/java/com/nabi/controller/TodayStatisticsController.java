package com.nabi.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation.AuthenticationPrincipal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.today.TodayStatisticsDto;
import com.nabi.service.TodayStatisticsService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/today")
public class TodayStatisticsController {

    private final TodayStatisticsService
        todayStatisticsService;


    // ========================================
    // 오늘의 학습 통계 조회
    // ========================================

    @GetMapping("/statistics")
    public ResponseEntity<TodayStatisticsDto> getStatistics(

        @AuthenticationPrincipal
        PrincipalDetails principal

    ) {

        if (principal == null ||
            principal.getMember() == null) {

            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "로그인 필요"
            );
        }

        Long memberId =
            principal.getMember().getMemberId();

        return ResponseEntity.ok(

            todayStatisticsService
                .getStatistics(memberId)
        );
    }

}