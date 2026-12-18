package com.nabi.dto.membership;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentHistoryResponseDto {

    private Long historyId;

    private Long membershipId;

    // 이용권 종류
    private String membershipType;

    // 이용권 이름
    private String membershipName;

    // 이용 개월 수
    private Integer durationMonths;

    // 결제 유형
    private String type;

    // 주문번호
    private String orderNo;

    // 기록된 결제 금액
    private Integer amount;

    // 테스트 결제 여부
    private Boolean testPayment;

    // 실제 청구 금액
    private Integer actualAmount;

    // 사용한 포인트
    private Integer usePoint;

    // 결제 수단 유형
    private String payType;

    // 결제 상태
    private String status;

    // 결제 카드 정보
    private String cardName;
    private String cardLast;

    // 이용 기간
    private LocalDateTime periodStart;
    private LocalDateTime periodEnd;

    // 결제 및 기록 시간
    private LocalDateTime paidAt;
    private LocalDateTime createdAt;
}