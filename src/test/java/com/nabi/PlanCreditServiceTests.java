package com.nabi;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.Optional;

import javax.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import com.nabi.entity.CreditBalance;
import com.nabi.entity.FeaturePolicy;
import com.nabi.repository.CreditHistoryRepository;
import com.nabi.repository.FeaturePolicyRepository;
import com.nabi.service.credit.CreditService;
import com.nabi.service.credit.CreditUsageService;
import com.nabi.service.plan.PlanCreditException;
import com.nabi.service.plan.PlanCreditServiceImpl;

/** 플래너 크레딧 규칙. DB 없이 돈다 */
class PlanCreditServiceTests {

	private final CreditService creditService = mock(CreditService.class);
	private final CreditUsageService usage = mock(CreditUsageService.class);
	private final CreditHistoryRepository history = mock(CreditHistoryRepository.class);
	private final FeaturePolicyRepository policies = mock(FeaturePolicyRepository.class);
	private final PlanCreditServiceImpl service = new PlanCreditServiceImpl();

	@BeforeEach
	void setUp() {
		ReflectionTestUtils.setField(service, "creditService", creditService);
		ReflectionTestUtils.setField(service, "creditUsageService", usage);
		ReflectionTestUtils.setField(service, "creditHistoryRepository", history);
		ReflectionTestUtils.setField(service, "featurePolicyRepository", policies);
		ReflectionTestUtils.setField(service, "em", mock(EntityManager.class));
		policy("AI_PLANNER_SAVE", 50);
		policy("AI_SUGGEST_STUDY", 700);
	}

	private void policy(String code, int cost) {
		when(policies.findById(code)).thenReturn(Optional.of(FeaturePolicy.builder().featureCode(code).creditCost(cost).build()));
	}

	private void balance(int n) {
		when(creditService.ensureCurrentCredit(eq(7L), any())).thenReturn(CreditBalance.builder().balance(n).build());
	}

	@Test
	void 플랜_저장은_한_번_차감하고_확정한다() {
		balance(50);
		service.chargePlanSave(7L);
		verify(usage).reserveInTransaction(eq(7L), eq("AI_PLANNER_SAVE"), eq(1), startsWith("PLAN_SAVE:"));
		verify(usage).completeInTransaction(eq(7L), startsWith("PLAN_SAVE:"));
	}

	@Test
	void 회원_잠금이_첫_조회다() {
		balance(50);
		service.chargePlanSave(7L);
		InOrder order = inOrder(creditService, policies);
		order.verify(creditService).ensureCurrentCredit(eq(7L), any());
		order.verify(policies).findById("AI_PLANNER_SAVE");
	}

	@Test
	void 모자라면_402로_막고_차감하지_않는다() {
		balance(49);
		PlanCreditException e = assertThrows(PlanCreditException.class, () -> service.chargePlanSave(7L));
		assertEquals(402, e.toResponse().getStatusCodeValue());
		assertEquals(49, e.toBody().get("remaining"));
		assertThrows(PlanCreditException.class, () -> service.checkPlanSave(7L));
		assertThrows(PlanCreditException.class, () -> service.reserveSuggest(7L, 3L, false));
		verifyNoInteractions(usage);
	}

	@Test
	void 제안은_처음에_700을_받는다() {
		balance(700);
		assertEquals("PLAN_SUGGEST:3:1", service.reserveSuggest(7L, 3L, false));
		verify(usage).reserveInTransaction(7L, "AI_SUGGEST_STUDY", 1, "PLAN_SUGGEST:3:1");
	}

	@Test
	void 환불한_뒤_다시_열면_새_번호로_받는다() {
		balance(700);
		when(history.existsByEventKey("REFUND:7:PLAN_SUGGEST:3:1")).thenReturn(true);
		assertEquals("PLAN_SUGGEST:3:2", service.reserveSuggest(7L, 3L, false));
		verify(usage).reserveInTransaction(7L, "AI_SUGGEST_STUDY", 1, "PLAN_SUGGEST:3:2");
	}

	@Test
	void 끝맺지_못한_차감은_잔액이_없어도_이어_쓴다() {
		balance(0);
		when(history.existsByEventKey("USE:7:PLAN_SUGGEST:3:1")).thenReturn(true);
		assertEquals("PLAN_SUGGEST:3:1", service.reserveSuggest(7L, 3L, false));
		verifyNoInteractions(usage);
	}

	@Test
	void 확정된_세트는_다시_받지_않는다() {
		balance(0);
		when(history.existsByEventKey("USE:7:PLAN_SUGGEST:3:1")).thenReturn(true);
		when(history.existsByEventKey("COMPLETE:7:PLAN_SUGGEST:3:1")).thenReturn(true);
		assertNull(service.reserveSuggest(7L, 3L, true));
		assertFalse(service.needsSuggestCharge(7L, 3L, true));
		verifyNoInteractions(usage);
	}

	@Test
	void 크레딧_전에_만든_카드는_낸_것으로_본다() {
		balance(0);
		assertNull(service.reserveSuggest(7L, 3L, true));
		assertFalse(service.needsSuggestCharge(7L, 3L, true));
		assertTrue(service.needsSuggestCharge(7L, 3L, false));
		verifyNoInteractions(usage);
	}

	@Test
	void 문제를_못_만들어_환불했으면_카드가_있어도_다시_받는다() {
		balance(700);
		when(history.existsByEventKey("USE:7:PLAN_SUGGEST:3:1")).thenReturn(true);
		when(history.existsByEventKey("REFUND:7:PLAN_SUGGEST:3:1")).thenReturn(true);
		assertTrue(service.needsSuggestCharge(7L, 3L, true));
		assertEquals("PLAN_SUGGEST:3:2", service.reserveSuggest(7L, 3L, true));
		verify(usage).reserveInTransaction(7L, "AI_SUGGEST_STUDY", 1, "PLAN_SUGGEST:3:2");
	}
}
