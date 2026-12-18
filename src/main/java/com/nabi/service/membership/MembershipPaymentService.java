package com.nabi.service.membership;

import com.nabi.dto.MembershipHistoryDto;
import com.nabi.dto.membership.MembershipPaymentRequestDto;

public interface MembershipPaymentService {

    // 개발 전용 테스트 결제
    MembershipHistoryDto testPayment(
            Long memberId,
            MembershipPaymentRequestDto request);
}