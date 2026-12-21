package com.nabi.service.plan;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.entity.FeaturePolicy;
import com.nabi.repository.CreditHistoryRepository;
import com.nabi.repository.FeaturePolicyRepository;
import com.nabi.service.credit.CreditService;
import com.nabi.service.credit.CreditUsageService;

@Service
public class PlanCreditServiceImpl implements PlanCreditService {

	// feature_policy의 코드 (sql/plan_credit_policy.sql과 같아야 함)
	private static final String PLAN_SAVE = "AI_PLANNER_SAVE";
	private static final String SUGGEST_STUDY = "AI_SUGGEST_STUDY";

	private static final ZoneId KST = ZoneId.of("Asia/Seoul");

	@Autowired
	private CreditService creditService;

	@Autowired
	private CreditUsageService creditUsageService;

	@Autowired
	private CreditHistoryRepository creditHistoryRepository;

	@Autowired
	private FeaturePolicyRepository featurePolicyRepository;

	@PersistenceContext
	private EntityManager em;

	@Override
	@Transactional
	public Map<String, Object> info(Long memberId) {
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("remaining", balance(memberId));
		out.put("planSaveCost", cost(PLAN_SAVE));
		out.put("suggestCost", cost(SUGGEST_STUDY));
		return out;
	}

	@Override
	@Transactional
	public void checkPlanSave(Long memberId) {
		check(memberId, PLAN_SAVE);
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void chargePlanSave(Long memberId) {
		check(memberId, PLAN_SAVE);                               // 회원 행을 잠근 채로 이어서 차감한다
		String key = "PLAN_SAVE:" + UUID.randomUUID();
		creditUsageService.reserveInTransaction(memberId, PLAN_SAVE, 1, key);
		creditUsageService.completeInTransaction(memberId, key);
	}

	@Override
	@Transactional
	public String reserveSuggest(Long memberId, Long suggestId, boolean conceptMade) {
		int remaining = balance(memberId);                        // 여기서 회원 행을 잠근다
		Scan sc = scan(memberId, suggestId, conceptMade);
		if (sc.paid) return null;                                 // 이미 냈다: 없는 것만 만든다
		if (sc.pendingKey != null) return sc.pendingKey;          // 끝맺지 못한 차감을 이어 쓴다
		int required = cost(SUGGEST_STUDY);
		if (remaining < required) throw new PlanCreditException(required, remaining);
		creditUsageService.reserveInTransaction(memberId, SUGGEST_STUDY, 1, sc.nextKey);
		return sc.nextKey;
	}

	@Override
	@Transactional(readOnly = true)
	public boolean needsSuggestCharge(Long memberId, Long suggestId, boolean conceptMade) {
		Scan sc = scan(memberId, suggestId, conceptMade);
		return !sc.paid && sc.pendingKey == null;
	}

	// 제안 하나의 차감 기록을 시도 번호 순서로 본다. 환불한 키는 다시 쓸 수 없어서 시도마다 번호를 올린다
	//  - 확정(COMPLETE)이 있으면 낸 것
	//  - 차감(USE)만 있으면 서버가 멈춰 끝맺지 못한 것 → 그 키를 이어 쓴다
	//  - 기록이 하나도 없는데 개념 카드가 있으면 크레딧을 받기 전에 만든 카드 → 낸 것으로 본다
	private Scan scan(Long memberId, Long suggestId, boolean conceptMade) {
		Scan sc = new Scan();
		boolean anyUse = false;
		for (int n = 1;; n++) {
			String key = "PLAN_SUGGEST:" + suggestId + ":" + n;
			String tail = ":" + memberId + ":" + key;
			if (!creditHistoryRepository.existsByEventKey("USE" + tail)
					&& !creditHistoryRepository.existsByEventKey("REFUND" + tail)) {
				sc.nextKey = key;
				sc.paid = !anyUse && conceptMade;
				return sc;
			}
			anyUse = true;
			if (creditHistoryRepository.existsByEventKey("REFUND" + tail)) continue;
			if (creditHistoryRepository.existsByEventKey("COMPLETE" + tail)) {
				sc.paid = true;
				return sc;
			}
			sc.pendingKey = key;
			return sc;
		}
	}

	private static class Scan {
		boolean paid;
		String pendingKey;
		String nextKey;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void completeSuggest(Long memberId, String requestKey) {
		creditUsageService.completeInTransaction(memberId, requestKey);
	}

	@Override
	@Transactional
	public void refundSuggest(Long memberId, String requestKey) {
		em.clear();
		creditUsageService.refundInTransaction(memberId, requestKey);
	}

	private void check(Long memberId, String featureCode) {
		int remaining = balance(memberId);                        // 회원 잠금이 첫 조회여야 한다. 먼저 다른 것을 읽으면 앞 요청의 저장이 안 보인다
		int required = cost(featureCode);
		if (remaining < required) throw new PlanCreditException(required, remaining);
	}

	// 지금 잔액. 요청 하나 동안 같은 영속성 컨텍스트를 쓰므로(open-in-view) 먼저 읽어 둔 잔액을 비워야
	// AI를 부르는 사이 다른 곳에서 쓴 크레딧이 보인다. 이번 달 지급이 아직이면 여기서 지급된다
	private int balance(Long memberId) {
		em.clear();
		return creditService.ensureCurrentCredit(memberId,
				LocalDateTime.now(KST).truncatedTo(ChronoUnit.MICROS)).getBalance();
	}

	private int cost(String featureCode) {
		FeaturePolicy policy = featurePolicyRepository.findById(featureCode).orElse(null);
		if (policy == null || policy.getCreditCost() == null) {
			throw new IllegalStateException("크레딧 정책이 없습니다: " + featureCode + " (sql/plan_credit_policy.sql)");
		}
		return policy.getCreditCost();
	}
}
