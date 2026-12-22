package com.nabi.service.membership;

import java.util.List;

import com.nabi.dto.membership.PaymentCardDto;
import com.nabi.dto.membership.PaymentHistoryResponseDto;

public interface PaymentQueryService {

    List<PaymentHistoryResponseDto> recentTestOrders();

    // 회원별 결제 내역 조회
    List<PaymentHistoryResponseDto> getPaymentHistory(
            Long memberId);

    // 결제 상세 조회
    PaymentHistoryResponseDto getPaymentDetail(
            Long memberId,
            Long historyId);

    // 등록된 결제 수단 조회
    List<PaymentCardDto> getPaymentCards(
            Long memberId);
}