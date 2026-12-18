package com.nabi.dto.point;

import lombok.Getter;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PointSummaryDto {

    // 현재 보유 포인트
    private Long currentPoints;

    // 누적 적립 포인트
    private Long totalEarnedPoints;

    // 누적 사용 포인트
    private Long totalUsedPoints;

    // 이번 달 적립 포인트
    private Long monthlyEarnedPoints;

    // 이번 달 사용 포인트
    private Long monthlyUsedPoints;
}