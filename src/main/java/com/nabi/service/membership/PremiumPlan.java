package com.nabi.service.membership;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.entity.Membership;
import com.nabi.repository.MembershipRepository;

final class PremiumPlan {

    private PremiumPlan() {}

    // 신규 구매와 변경 예약에만 적용한다. 기존 가입자의 이용 기간은 재계산하지 않는다.
    static void validate(Membership plan, MembershipRepository plans) {
        if (!"PREMIUM".equals(plan.getType()) || !Boolean.TRUE.equals(plan.getIsUse())
                || plan.getDurationMonths() == null || !java.util.Set.of(1, 6, 12).contains(plan.getDurationMonths())
                || plan.getPrice() == null || plan.getPrice() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "선택할 수 없는 요금제입니다.");
        }

        if (plan.getDurationMonths() == 1) return;

        // 장기권도 월 지급량은 1개월권과 같아야 한다.
        plans.findByTypeAndDurationMonthsAndIsUseTrue("PREMIUM", 1)
                .filter(monthly -> monthly.getMonthlyCredits() != null
                        && monthly.getMonthlyCredits().equals(plan.getMonthlyCredits()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "프리미엄 월 크레딧 설정을 확인해 주세요."));
    }
}
