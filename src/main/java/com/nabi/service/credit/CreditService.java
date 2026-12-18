package com.nabi.service.credit;

import java.time.LocalDateTime;

import com.nabi.entity.CreditBalance;

public interface CreditService {

    // 현재 크레딧 조회 및 필요 시 최초 지급·갱신
    CreditBalance ensureCurrentCredit(
            Long memberId,
            LocalDateTime now);

}