package com.nabi.service.membership;

import com.nabi.dto.membership.MembershipPaymentRequestDto;
import com.nabi.dto.membership.PaymentHistoryResponseDto;

public interface MembershipPaymentService {
    PaymentHistoryResponseDto purchase(Long memberId, MembershipPaymentRequestDto request);
    PaymentHistoryResponseDto reconcile(Long memberId, Long historyId);
    PaymentHistoryResponseDto cancel(Long memberId, Long historyId);
    PaymentHistoryResponseDto renew(Long memberId, Long subscriptionId);
}
