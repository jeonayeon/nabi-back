package com.nabi.exception;

import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import com.nabi.service.membership.MembershipService;
import com.nabi.util.AuthenticatedMemberUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import com.nabi.service.plan.PlanCreditException;

@RequiredArgsConstructor
@RestControllerAdvice
public class CreditShortHandler {
    private final MembershipService memberships;
    private final AuthenticatedMemberUtil members;

    @ExceptionHandler(PlanCreditException.class)
    public ResponseEntity<Map<String, Object>> insufficientCredits(PlanCreditException error, Authentication authentication) {
        var body = error.toBody();
        var membership = memberships.getCurrentMembership(members.getMemberId(authentication));
        var end = membership.getCreditPeriodEnd();
        boolean renews = end != null && membership.getEndAt() != null && end.isBefore(membership.getEndAt());
        body.put("membershipType", membership.getType());
        body.put("nextCreditRenewalAt", renews ? end : null);
        body.put("nextCreditAmount", renews ? membership.getMonthlyCredits() : null);
        return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED).body(body);
    }
}
