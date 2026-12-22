package com.nabi.controller;

import com.nabi.auth.PrincipalDetails;
import com.nabi.dto.membership.MembershipPaymentRequestDto;
import com.nabi.dto.membership.PaymentHistoryResponseDto;
import com.nabi.service.membership.BillingCards;
import com.nabi.service.membership.MembershipPaymentService;
import com.nabi.service.membership.TossGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/membership/payment/toss")
public class MembershipPaymentController {
    private final MembershipPaymentService payments;
    private final BillingCards cards;
    private final TossGateway toss;

    private Long member(PrincipalDetails principal) {
        if (principal == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return principal.getMember().getMemberId();
    }

    @GetMapping("/availability")
    public Map<String, Boolean> availability(@AuthenticationPrincipal PrincipalDetails principal) {
        return Map.of("enabled", toss.enabled(member(principal)));
    }

    @PostMapping("/registrations")
    public Map<String, String> start(@AuthenticationPrincipal PrincipalDetails principal) {
        return cards.start(member(principal));
    }

    @PostMapping("/registrations/{requestId}")
    public Map<String, Long> finish(@AuthenticationPrincipal PrincipalDetails principal,
            @PathVariable String requestId, @RequestBody Map<String, String> body) {
        return Map.of("cardId", cards.finish(member(principal), requestId,
                body.get("customerKey"), body.get("authKey")));
    }

    @PutMapping("/cards/{cardId}/default")
    public void change(@AuthenticationPrincipal PrincipalDetails principal, @PathVariable Long cardId) {
        cards.manage(member(principal), cardId, false);
    }

    @DeleteMapping("/cards/{cardId}")
    public void remove(@AuthenticationPrincipal PrincipalDetails principal, @PathVariable Long cardId) {
        cards.manage(member(principal), cardId, true);
    }

    @PostMapping("/orders")
    public PaymentHistoryResponseDto purchase(@AuthenticationPrincipal PrincipalDetails principal,
            @RequestBody MembershipPaymentRequestDto request) {
        return payments.purchase(member(principal), request);
    }

    @PostMapping("/orders/{historyId}/reconcile")
    public PaymentHistoryResponseDto reconcile(@AuthenticationPrincipal PrincipalDetails principal,
            @PathVariable Long historyId) {
        return payments.reconcile(member(principal), historyId);
    }

    @PostMapping("/orders/{historyId}/cancel")
    public PaymentHistoryResponseDto cancel(@AuthenticationPrincipal PrincipalDetails principal,
            @PathVariable Long historyId) {
        return payments.cancel(member(principal), historyId);
    }

    @ExceptionHandler(TossGateway.Declined.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public void rejected() {}
}
