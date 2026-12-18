package com.nabi.service.plan;

import java.util.Map;

/**
 * 플래너 이용 자격(프리미엄 멤버십) 확인.
 * 기준은 마이페이지의 현재 이용권(/membership/current)과 같다:
 * PREMIUM 요금제 + status SUCCESS + 시작 ≤ 지금 < 끝나는 시간 (한국 시간)
 */
public interface PlanMembershipService {

	/** 막힌 요청의 응답 error 값 */
	String DENIED = "MEMBERSHIP_REQUIRED";

	/** 지금 플래너를 쓸 수 있는지 */
	boolean isPremium(Long memberId);

	/** 화면용: {"premium": true/false, "endAt": 끝나는 시간 또는 null} */
	Map<String, Object> info(Long memberId);
}
