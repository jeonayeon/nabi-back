package com.nabi.controller.mymembership;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.auth.PrincipalDetails;
import com.nabi.service.membership.PremiumCheckService;

/**
 * 화면 입구에서 "이 학생이 프리미엄인지" 미리 알려주는 API.
 *
 * 프론트의 PremiumLock 컴포넌트에 넘길 값을 여기서 받는다.
 *   GET /premium/check
 *   → {"premium": true,  "endAt": "2027-01-20T00:00"}  멤버십 있음
 *   → {"premium": false, "endAt": null}                멤버십 없음 (로그인 안 했을 때도)
 *
 *   <PremiumLock locked={!premium} title="입시 컨설팅"> ... </PremiumLock>
 *
 * ※ 주소를 /consult 아래에 두면 PremiumWebConfig 에 막혀서 멤버십 없는 학생은 확인조차 못 한다.
 *    그래서 막지 않는 /premium 아래에 따로 둔다.
 */
@RestController
public class PremiumCheckController {

	// 프리미엄 멤버십이 있는지 확인해 주는 서비스
	@Autowired
	private PremiumCheckService premiumCheckService;

	// 지금 로그인한 학생의 프리미엄 여부와 끝나는 시간
	@GetMapping("/premium/check")
	public ResponseEntity<Map<String, Object>> check(@AuthenticationPrincipal PrincipalDetails principalDetails) {
		// 로그인 안 했으면 회원 번호가 없으니 null 을 넘긴다 → 서비스가 {"premium": false, "endAt": null} 을 돌려줌
		Long memberId = principalDetails == null ? null : principalDetails.getMember().getMemberId();
		return ResponseEntity.ok(premiumCheckService.info(memberId));
	}
}
