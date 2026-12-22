package com.nabi.service.credit;

import java.time.LocalDateTime;

import com.nabi.entity.CreditBalance;

public interface CreditService {

    // 최초 가입 및 재가입 크레딧 지갑 생성
    void grantSignupCredit(Long memberId, boolean firstSignup);

    // 현재 크레딧 조회 및 필요 시 갱신
    CreditBalance ensureCurrentCredit(
            Long memberId,
            LocalDateTime now);
}