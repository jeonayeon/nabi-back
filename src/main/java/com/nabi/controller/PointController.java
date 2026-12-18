package com.nabi.controller;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation.AuthenticationPrincipal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;

import com.nabi.dto.point.PointSummaryDto;
import com.nabi.dto.point.PointHistoryResponseDto;

import com.nabi.service.point.PointService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/point")
public class PointController {

    private final PointService pointService;

    // ========================================
    // 1. 포인트 요약 조회
    // ========================================

    @GetMapping("/summary")
    public ResponseEntity<PointSummaryDto> getSummary(
            @AuthenticationPrincipal
            PrincipalDetails principalDetails) {

        if (principalDetails == null) {

            return ResponseEntity
                    .status(401)
                    .build();
        }

        Long memberId =
                principalDetails
                        .getMember()
                        .getMemberId();

        return ResponseEntity.ok(
                pointService.getSummary(memberId));
    }

    // ========================================
    // 2. 포인트 내역 조회
    // ========================================

    @GetMapping("/history")
    public ResponseEntity<Page<PointHistoryResponseDto>>
            getHistory(

                    @AuthenticationPrincipal
                    PrincipalDetails principalDetails,

                    @RequestParam(
                            name = "type",
                            defaultValue = "ALL")
                    String type,

                    @RequestParam(
                            name = "page",
                            defaultValue = "0")
                    int page,

                    @RequestParam(
                            name = "size",
                            defaultValue = "10")
                    int size) {

        if (principalDetails == null) {

            return ResponseEntity
                    .status(401)
                    .build();
        }

        Long memberId =
                principalDetails
                        .getMember()
                        .getMemberId();

        return ResponseEntity.ok(
                pointService.getHistory(
                        memberId,
                        type,
                        page,
                        size));
    }
}