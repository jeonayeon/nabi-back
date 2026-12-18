package com.nabi.service.plan;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.entity.MembershipUser;
import com.nabi.repository.MembershipUserRepository;

@Service
public class PlanMembershipServiceImpl implements PlanMembershipService {

	private static final ZoneId KST = ZoneId.of("Asia/Seoul");

	@Autowired
	private MembershipUserRepository membershipUserRepository;

	@Override
	@Transactional(readOnly = true)
	public boolean isPremium(Long memberId) {
		return current(memberId) != null;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> info(Long memberId) {
		MembershipUser mu = current(memberId);
		Map<String, Object> res = new LinkedHashMap<>();
		res.put("premium", mu != null);
		res.put("endAt", mu == null ? null : mu.getEndAt());
		return res;
	}

	// 지금 유효한 프리미엄 이용권 (여러 개면 가장 최근 것)
	private MembershipUser current(Long memberId) {
		if (memberId == null) return null;
		LocalDateTime now = LocalDateTime.now(KST);
		return membershipUserRepository.findByMember_MemberIdOrderByMembershipUserIdDesc(memberId).stream()
				.filter(mu -> mu.getMembership() != null && "PREMIUM".equals(mu.getMembership().getType()))
				.filter(mu -> "SUCCESS".equals(mu.getStatus()))
				.filter(mu -> mu.getStartAt() != null && !mu.getStartAt().isAfter(now))
				.filter(mu -> mu.getEndAt() != null && mu.getEndAt().isAfter(now))
				.findFirst()
				.orElse(null);
	}
}
