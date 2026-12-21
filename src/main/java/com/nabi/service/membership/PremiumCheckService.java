package com.nabi.service.membership;

import java.util.Map;

/**
 * 족보·입시 컨설팅을 쓸 수 있는지(= 프리미엄 멤버십이 있는지) 확인하는 서비스.
 *
 * "프리미엄 멤버십이 있다"의 기준 (네 가지를 모두 만족해야 함)
 *   1. 요금제 종류가 PREMIUM 이다
 *   2. 결제 상태(status)가 SUCCESS 다 (결제 실패·취소된 건 제외)
 *   3. 이용 시작 시간이 지금이거나 지금보다 앞이다 (아직 시작 안 한 건 제외)
 *   4. 끝나는 시간이 지금보다 뒤다 (이미 끝난 건 제외)
 *   ※ "지금"은 한국 시간 기준
 *
 * 실제 계산은 PremiumCheckServiceImpl 에 있고,
 * PremiumInterceptor 가 요청이 들어올 때마다 isPremium() 을 불러서 막을지 말지 정한다.
 */
public interface PremiumCheckService {

	// 막힌 요청에 돌려주는 error 값.
	// 프론트는 응답의 error 가 이 값이면 "멤버십이 필요해요" 안내(결제 화면 이동 등)를 띄우면 된다.
	String DENIED = "MEMBERSHIP_REQUIRED";

	// 이 회원이 지금 프리미엄 멤버십을 쓰고 있는지.
	// true  = 쓸 수 있음 (요청 통과)
	// false = 못 씀 (인터셉터가 403 으로 막음). memberId 가 null 이어도 false
	boolean isPremium(Long memberId);

	// 화면에 보여주기 위한 정보.
	// 예) 멤버십 있음: {"premium": true,  "endAt": "2027-01-20T00:00"}
	//     멤버십 없음: {"premium": false, "endAt": null}
	// 화면 입구에서 먼저 불러서 "멤버십 끝나는 날" 표시나 잠금 안내에 쓸 수 있다.
	Map<String, Object> info(Long memberId);
}
