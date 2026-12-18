package com.nabi.service.membership;

import java.util.List;

import com.nabi.dto.MembershipDto;
import com.nabi.dto.membership.MembershipCurrentDto;

public interface MembershipService {

    // 이용 가능한 요금제 목록 조회
    List<MembershipDto> getMembershipPlans();

    // 로그인 회원의 현재 이용권 조회
    MembershipCurrentDto getCurrentMembership(Long memberId);

    // 이용 기간 변경 예약
    void changeMembershipPeriod(
            Long memberId,
            Long nextMembershipId);

    // 구독 해지 예약
    void cancelMembership(Long memberId);

}