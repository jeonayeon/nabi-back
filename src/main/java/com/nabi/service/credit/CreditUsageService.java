package com.nabi.service.credit;

import com.nabi.dto.credit.CreditUsageDto;

public interface CreditUsageService {

    // AI 사용 전 크레딧 선차감
    CreditUsageDto reserve(
            Long memberId,
            String featureCode,
            int quantity,
            String requestKey);

    // AI 실행 및 결과 저장 성공
    CreditUsageDto complete(
            Long memberId,
            String requestKey);

    // AI 실행 또는 결과 저장 실패
    CreditUsageDto refund(
            Long memberId,
            String requestKey);
    
    // 기존 트랜잭션에 참여하여 크레딧 선차감
    CreditUsageDto reserveInTransaction(
            Long memberId,
            String featureCode,
            int quantity,
            String requestKey);

    // 기존 트랜잭션에 참여하여 차감 확정
    CreditUsageDto completeInTransaction(
            Long memberId,
            String requestKey);

    // 기존 트랜잭션에 참여하여 크레딧 복구
    CreditUsageDto refundInTransaction(
            Long memberId,
            String requestKey);
}