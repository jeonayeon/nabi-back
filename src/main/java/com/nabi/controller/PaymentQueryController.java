
package com.nabi.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;

import com.nabi.dto.membership.PaymentCardDto;
import com.nabi.dto.membership.PaymentHistoryResponseDto;

import com.nabi.service.membership.PaymentQueryService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/membership/payment")
public class PaymentQueryController {

    private final PaymentQueryService paymentQueryService;

    // ========================================
    // 1. 회원별 결제 내역 조회
    // ========================================

    @GetMapping("/history")
    public ResponseEntity<List<PaymentHistoryResponseDto>>
            getPaymentHistory(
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
                paymentQueryService
                        .getPaymentHistory(memberId));
    }

    // ========================================
    // 2. 결제 상세 조회
    // ========================================

    @GetMapping("/history/{historyId}")
    public ResponseEntity<PaymentHistoryResponseDto>
            getPaymentDetail(

                    @AuthenticationPrincipal
                    PrincipalDetails principalDetails,

                    @PathVariable("historyId")
                    Long historyId) {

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
                paymentQueryService
                        .getPaymentDetail(
                                memberId,
                                historyId));
    }

    // ========================================
    // 3. 회원별 결제 수단 조회
    // ========================================

    @GetMapping("/cards")
    public ResponseEntity<List<PaymentCardDto>>
            getPaymentCards(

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
                paymentQueryService
                        .getPaymentCards(memberId));
    }
}
