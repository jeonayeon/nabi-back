
package com.nabi.service.membership;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.membership.PaymentCardDto;
import com.nabi.dto.membership.PaymentHistoryResponseDto;

import com.nabi.entity.Card;
import com.nabi.entity.Membership;
import com.nabi.entity.MembershipHistory;

import com.nabi.repository.CardRepository;
import com.nabi.repository.MembershipHistoryRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentQueryServiceImpl
        implements PaymentQueryService {

    private final CardRepository cardRepository;

    private final MembershipHistoryRepository
            membershipHistoryRepository;

    // ========================================
    // 1. 회원별 결제 내역 조회
    // ========================================

    @Override
    public List<PaymentHistoryResponseDto> getPaymentHistory(
            Long memberId) {

        return membershipHistoryRepository
                .findByMember_MemberIdOrderByHistoryIdDesc(
                        memberId)
                .stream()
                .map(this::toPaymentHistoryDto)
                .collect(Collectors.toList());
    }

    // ========================================
    // 2. 결제 상세 조회
    // ========================================

    @Override
    public PaymentHistoryResponseDto getPaymentDetail(
            Long memberId,
            Long historyId) {

        MembershipHistory history =
                membershipHistoryRepository
                        .findByHistoryIdAndMember_MemberId(
                                historyId,
                                memberId)
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "결제 내역을 찾을 수 없습니다."));

        return toPaymentHistoryDto(history);
    }

    // ========================================
    // 3. 등록된 결제 수단 조회
    // ========================================

    @Override
    public List<PaymentCardDto> getPaymentCards(
            Long memberId) {

        return cardRepository
                .findByMember_MemberIdAndStatusAndDeletedAtIsNullOrderByIsDefaultDescCardIdDesc(
                        memberId,
                        "ACTIVE")
                .stream()
                .map(this::toPaymentCardDto)
                .collect(Collectors.toList());
    }

    // ========================================
    // 4. 결제 내역 DTO 변환
    // ========================================

    private PaymentHistoryResponseDto toPaymentHistoryDto(
            MembershipHistory history) {

        Membership membership =
                history.getMembership();

        Card card = history.getCard();

        boolean testPayment =
                "TEST".equals(history.getPayType());

        // 이용권 이름
        String membershipName = "이용권";

        if (membership != null) {

            if ("PREMIUM".equals(membership.getType())) {

                membershipName = "프리미엄";

            } else if ("FREE".equals(membership.getType())) {

                membershipName = "무료";
            }
        }

        // TEST 결제는 실제 청구되지 않음
        // 실제 PG 결제 금액은 추후 승인 결과와 연동
        Integer actualAmount = testPayment ? 0 : null;

        return PaymentHistoryResponseDto.builder()

                .historyId(history.getHistoryId())

                .membershipId(
                        membership == null
                                ? null
                                : membership.getMembershipId())

                .membershipType(
                        membership == null
                                ? null
                                : membership.getType())

                .membershipName(membershipName)

                .durationMonths(
                        membership == null
                                ? null
                                : membership.getDurationMonths())

                .type(history.getType())

                .orderNo(history.getOrderNo())

                .amount(history.getAmount())

                .testPayment(testPayment)

                .actualAmount(actualAmount)

                .usePoint(history.getUsePoint())

                .payType(history.getPayType())

                .status(history.getStatus())

                .cardName(
                        card == null
                                ? null
                                : card.getCardName())

                .cardLast(
                        card == null
                                ? null
                                : card.getLast())

                .periodStart(history.getPeriodStart())

                .periodEnd(history.getPeriodEnd())

                .paidAt(history.getPaidAt())

                .createdAt(history.getCreatedAt())

                .build();
    }

    // ========================================
    // 5. 카드 조회 DTO 변환
    // ========================================

    private PaymentCardDto toPaymentCardDto(Card card) {

        return PaymentCardDto.builder()

                .cardId(card.getCardId())

                .cardName(card.getCardName())

                .last(card.getLast())

                .isDefault(card.getIsDefault())

                .createdAt(card.getCreatedAt())

                .status(card.getStatus())

                .build();
    }
}
