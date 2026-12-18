package com.nabi.dto.credit;

import lombok.Getter;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreditUsageDto {

    private Long memberId;

    private Long creditBalanceId;

    private String featureCode;

    // AI 요청 식별키
    private String requestKey;

    // 차감된 크레딧
    private Integer usedCredits;

    // 처리 시점의 남은 크레딧
    private Integer remainingCredits;

    // RESERVED / COMPLETED / REFUNDED
    private String status;
}