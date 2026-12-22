package com.nabi.dto.membership;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class MembershipPaymentRequestDto {

    // 선택한 요금제 ID
    private Long membershipId;
    private Long cardId;

    // 사용자가 확인한 결제 금액
    private Integer amount;

    // 중복 결제 방지 요청 식별키
    private String idempotencyKey;

    // 테스트 결제 동의 여부
    private Boolean paymentAgreed;

    // 이용 및 환불 정책 확인 여부
    private Boolean termsAgreed;
}