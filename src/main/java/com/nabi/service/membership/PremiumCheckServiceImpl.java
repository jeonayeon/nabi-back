package com.nabi.service.membership;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.entity.MembershipUser;
import com.nabi.repository.MembershipUserRepository;

/**
 * PremiumCheckService 의 실제 구현.
 *
 * 흐름
 *   1. current() 가 회원의 이용권(membership_user)을 전부 가져와서
 *      "지금 쓸 수 있는 프리미엄 이용권"을 하나 찾는다 (없으면 null)
 *   2. isPremium() 은 찾았는지(null 이 아닌지)만 본다
 *   3. info() 는 찾은 이용권의 끝나는 시간까지 담아서 돌려준다
 */
@Service
public class PremiumCheckServiceImpl implements PremiumCheckService {

	// 한국 시간대. 서버가 해외(UTC)에 있어도 "지금"을 한국 시간으로 계산하려고 쓴다.
	// DB 의 시작·끝 시간이 한국 시간으로 저장돼 있어서 같은 기준으로 비교해야 한다.
	private static final ZoneId KST = ZoneId.of("Asia/Seoul");

	// 회원 이용권(membership_user 테이블)을 읽어오는 레포지토리
	@Autowired
	private MembershipUserRepository membershipUserRepository;

	// 지금 프리미엄 멤버십이 있는지: 유효한 이용권을 찾았으면 true, 못 찾았으면 false
	// readOnly = true: 읽기만 하는 조회라서 DB 에 쓰기 잠금을 걸지 않아 조금 더 가볍다
	@Override
	@Transactional(readOnly = true)
	public boolean isPremium(Long memberId) {
		return current(memberId) != null;
	}

	// 화면용 정보: {"premium": true/false, "endAt": 끝나는 시간 또는 null}
	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> info(Long memberId) {
		MembershipUser mu = current(memberId);              // 지금 유효한 이용권 (없으면 null)
		Map<String, Object> res = new LinkedHashMap<>();    // LinkedHashMap: 넣은 순서대로 JSON 에 나오게
		res.put("premium", mu != null);                     // 이용권이 있으면 true
		res.put("endAt", mu == null ? null : mu.getEndAt()); // 있으면 끝나는 시간, 없으면 null
		return res;
	}

	// 지금 유효한 프리미엄 이용권 하나를 찾는다 (여러 개면 가장 최근에 산 것). 없으면 null.
	private MembershipUser current(Long memberId) {
		if (memberId == null) return null;                  // 로그인 정보가 없으면 찾을 것도 없음
		LocalDateTime now = LocalDateTime.now(KST);         // 지금 (한국 시간)

		// 이 회원의 이용권을 최신순(membershipUserId 큰 것부터)으로 전부 가져와서
		// 아래 조건을 하나씩 걸러낸다. 끝까지 남은 것 중 첫 번째(= 가장 최근 것)를 쓴다.
		return membershipUserRepository.findByMember_MemberIdOrderByMembershipUserIdDesc(memberId).stream()
				// 1) 요금제가 PREMIUM 인 것만 (다른 요금제는 제외)
				.filter(mu -> mu.getMembership() != null && "PREMIUM".equals(mu.getMembership().getType()))
				// 2) 결제가 성공한 것만 (실패·취소·대기 제외)
				.filter(mu -> "SUCCESS".equals(mu.getStatus()))
				// 3) 이미 시작한 것만: 시작 시간이 지금보다 뒤가 아니면 OK (시작 ≤ 지금)
				.filter(mu -> mu.getStartAt() != null && !mu.getStartAt().isAfter(now))
				// 4) 아직 안 끝난 것만: 끝나는 시간이 지금보다 뒤 (지금 < 끝)
				.filter(mu -> mu.getEndAt() != null && mu.getEndAt().isAfter(now))
				.findFirst()     // 남은 것 중 첫 번째 = 가장 최근 이용권
				.orElse(null);   // 하나도 안 남았으면 null = 멤버십 없음
	}
}
