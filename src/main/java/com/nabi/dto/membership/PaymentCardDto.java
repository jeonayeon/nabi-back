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
public class PaymentCardDto {

    private Long cardId;
    private Boolean tossTest;

    // 카드사 또는 카드 이름
    private String cardName;

    // 카드번호 끝 4자리
    private String last;

    // 기본 결제 수단 여부
    private Boolean isDefault;

    // 카드 등록일
    private LocalDateTime createdAt;

    // 카드 상태
    private String status;
}