package com.nabi.controller;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation.AuthenticationPrincipal;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;

import com.nabi.dto.MembershipHistoryDto;
import com.nabi.dto.membership.MembershipPaymentRequestDto;

import com.nabi.service.membership.MembershipPaymentService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/membership/payment")
@ConditionalOnProperty(
        name = "nabi.payment.test-enabled",
        havingValue = "true")
public class MembershipPaymentController {

    private final MembershipPaymentService
            membershipPaymentService;

    // ========================================
    // 1. 개발 전용 테스트 결제
    // ========================================

    @PostMapping("/test")
    public ResponseEntity<MembershipHistoryDto> testPayment(
            @AuthenticationPrincipal
            PrincipalDetails principalDetails,

            @RequestBody
            MembershipPaymentRequestDto request) {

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
                membershipPaymentService
                        .testPayment(memberId, request));
    }
}