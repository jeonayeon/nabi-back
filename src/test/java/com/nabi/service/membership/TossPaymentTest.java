package com.nabi.service.membership;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nabi.dto.membership.MembershipPaymentRequestDto;
import com.nabi.entity.*;
import com.nabi.repository.*;
import com.nabi.service.credit.CreditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import javax.persistence.EntityManager;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// 외부 PG, DB, 애플리케이션 스케줄러를 실행하지 않는다.
class TossPaymentTest {
    private final MembershipRepository plans = mock(MembershipRepository.class);
    private final MembershipUserRepository users = mock(MembershipUserRepository.class);
    private final MembershipHistoryRepository history = mock(MembershipHistoryRepository.class);
    private final CreditService credits = mock(CreditService.class);
    private final CreditBalanceRepository balances = mock(CreditBalanceRepository.class);
    private final CreditHistoryRepository usages = mock(CreditHistoryRepository.class);
    private final TossGateway toss = mock(TossGateway.class);
    private final CardRepository cards = mock(CardRepository.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final TransactionTemplate tx = new TransactionTemplate(mock(PlatformTransactionManager.class));
    private final BillingCards billing = new BillingCards(members, cards, users, history, db, tx, toss);
    private final MembershipPaymentServiceImpl service = new MembershipPaymentServiceImpl(
            plans, users, history, credits, balances, usages, billing, toss, tx,
            new PaymentQueryServiceImpl(cards, history), mock(EntityManager.class));
    private final Member member = Member.builder().memberId(1L).status("ACTIVE").build();
    private final Card card = Card.builder().cardId(7L).member(member).isDefault(true)
            .billingKeyEncrypted("toss-test:v1:mock").build();
    private final Map<Long, MembershipHistory> orders = new HashMap<>();
    private final ObjectMapper json = new ObjectMapper();
    private Membership plan;
    private MembershipPaymentRequestDto request;

    @BeforeEach
    void setup() {
        when(members.findByIdForUpdate(1L)).thenReturn(Optional.of(member));
        when(cards.findByMember_MemberIdAndStatusAndDeletedAtIsNullOrderByIsDefaultDescCardIdDesc(1L, "ACTIVE"))
                .thenReturn(List.of(card));
        when(db.queryForObject(anyString(), eq(String.class), eq(1L))).thenReturn("customer");
        when(toss.protect(eq(1L), anyString(), eq(false))).thenReturn("opaque");
        when(plans.findByTypeAndDurationMonthsAndIsUseTrue("PREMIUM", 1))
                .thenReturn(Optional.of(Membership.builder().monthlyCredits(10000).build()));
        when(history.saveAndFlush(any())).thenAnswer(call -> {
            MembershipHistory order = call.getArgument(0);
            order.setHistoryId(orders.size() + 1L);
            orders.put(order.getHistoryId(), order);
            return order;
        });
        when(history.findByHistoryIdAndMember_MemberId(anyLong(), eq(1L)))
                .thenAnswer(call -> Optional.ofNullable(orders.get(call.getArgument(0))));
        when(history.findByIdempotencyKey(anyString())).thenAnswer(call -> orders.values().stream()
                .filter(h -> h.getIdempotencyKey().equals(call.getArgument(0))).findFirst());
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));
        when(toss.charge(anyLong(), anyString(), anyString(), anyString(), anyInt(), anyString()))
                .thenAnswer(call -> approved());
        product(6, 108000);
    }

    private ObjectNode approved() {
        MembershipHistory order = orders.get(1L);
        return json.createObjectNode().put("orderId", order.getOrderNo()).put("paymentKey", "opaque")
                .put("method", "카드").put("status", "DONE").put("currency", "KRW")
                .put("totalAmount", order.getAmount()).put("balanceAmount", order.getAmount())
                .put("approvedAt", OffsetDateTime.now(ZoneOffset.ofHours(9)).minusSeconds(2).withNano(0).toString());
    }

    private void product(int months, int amount) {
        plan = Membership.builder().membershipId(2L).type("PREMIUM").isUse(true).price(amount)
                .durationMonths(months).monthlyCredits(10000).build();
        when(plans.findById(2L)).thenReturn(Optional.of(plan));
        request = new MembershipPaymentRequestDto(2L, 7L, amount, UUID.randomUUID().toString(), true, true);
    }

    @ParameterizedTest
    @CsvSource({"1,19800", "6,108000", "12,198000"})
    void approvalOnce(int months, int price) {
        product(months, price);
        var result = service.purchase(1L, request);
        assertEquals("SUCCESS", result.getStatus());
        assertEquals(price, result.getAmount());
        assertEquals(result.getPeriodStart().plusMonths(months), result.getPeriodEnd());
        assertEquals(result.getPeriodEnd(), orders.get(1L).getMembershipUser().getNextPayAt());
        service.purchase(1L, request);
        verify(toss).charge(eq(1L), anyString(), anyString(), anyString(), eq(price), anyString());
        verify(credits).ensureCurrentCredit(eq(1L), any());
    }

    @Test
    void invalidPurchase() {
        request.setAmount(18000);
        assertThrows(ResponseStatusException.class, () -> service.purchase(1L, request));
        request.setAmount(108000);
        plan.setMonthlyCredits(60000);
        assertThrows(ResponseStatusException.class, () -> service.purchase(1L, request));
        plan.setMonthlyCredits(10000);
        request.setCardId(99L);
        assertThrows(ResponseStatusException.class, () -> service.purchase(1L, request));
        plan.setType("BASIC");
        plan.setIsUse(false);
        request.setCardId(7L);
        assertThrows(ResponseStatusException.class, () -> service.purchase(1L, request));
        verifyNoInteractions(credits);
        verify(history, never()).saveAndFlush(any());
    }

    @Test
    void rejected() {
        doThrow(new TossGateway.Declined()).when(toss).charge(anyLong(), any(), any(), any(), anyInt(), any());
        assertEquals("FAILED", service.purchase(1L, request).getStatus());
        verifyNoInteractions(credits);
    }

    @Test
    void pendingAndRecovery() {
        doThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY)).when(toss)
                .charge(anyLong(), any(), any(), any(), anyInt(), any());
        when(toss.lookup(anyLong(), anyString())).thenAnswer(call -> approved().put("totalAmount", 1))
                .thenAnswer(call -> approved().put("orderId", "different")).thenAnswer(call -> approved());
        assertEquals("PENDING", service.purchase(1L, request).getStatus());
        assertEquals("PENDING", service.reconcile(1L, 1L).getStatus());
        verifyNoInteractions(credits);
        assertEquals("SUCCESS", service.reconcile(1L, 1L).getStatus());
        verify(toss).charge(anyLong(), any(), any(), any(), anyInt(), any());
    }

    @Test
    void failedActivationLeavesRecoverableOrder() {
        when(users.save(any())).thenThrow(new IllegalStateException());
        assertThrows(IllegalStateException.class, () -> service.purchase(1L, request));
        assertEquals("PENDING", orders.get(1L).getStatus());
        verifyNoInteractions(credits);
        doAnswer(call -> call.getArgument(0)).when(users).save(any());
        when(toss.lookup(anyLong(), anyString())).thenAnswer(call -> approved());
        assertEquals("SUCCESS", service.reconcile(1L, 1L).getStatus());
        verify(credits).ensureCurrentCredit(eq(1L), any());
        verify(toss).charge(anyLong(), any(), any(), any(), anyInt(), any());
    }

    @Test
    void renewSelectedPlanOnce() {
        var end = BillingCards.now().withHour(0).withMinute(0).withSecond(0).withNano(0);
        var previous = MembershipUser.builder().member(member).membershipUserId(9L).status("SUCCESS")
                .membership(Membership.builder().type("PREMIUM").build()).card(card).autoPayment(true)
                .startAt(end.minusMonths(1)).nextPayAt(end).endAt(end).nextMembership(plan).build();
        when(users.findByMember_MemberIdOrderByMembershipUserIdDesc(1L)).thenReturn(List.of(previous));
        previous.setCancelAt(end);
        assertThrows(ResponseStatusException.class, () -> service.renew(1L, 9L));
        previous.setCancelAt(null);
        assertEquals(6, service.renew(1L, 9L).getDurationMonths());
        service.renew(1L, 9L);
        verify(toss).charge(anyLong(), any(), any(), any(), eq(108000), any());
    }

    @Test
    void cancelAndRecoverWithoutSecondCancel() {
        var start = service.purchase(1L, request).getPeriodStart();
        var free = CreditBalance.builder().periodStart(start.withDayOfMonth(1).toLocalDate().atStartOfDay())
                .periodEnd(start).balance(1234).granted(2000).build();
        var paid = CreditBalance.builder().periodStart(start).periodEnd(start.plusMonths(1))
                .creditBalanceId(3L).balance(10000).granted(10000).build();
        when(balances.findByMember_MemberIdAndPeriodStart(1L, start)).thenReturn(Optional.of(paid));
        when(balances.findByMember_MemberIdOrderByPeriodStartDesc(1L)).thenReturn(List.of(paid, free));
        when(usages.existsByCreditBalance_CreditBalanceIdAndType(3L, "USE")).thenReturn(true, false);
        assertThrows(ResponseStatusException.class, () -> service.cancel(1L, 1L));
        when(toss.cancel(anyLong(), any(), any())).thenThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY));
        assertThrows(ResponseStatusException.class, () -> service.cancel(1L, 1L));
        assertEquals("SUCCESS", orders.get(1L).getStatus());
        var canceled = approved().put("status", "CANCELED").put("balanceAmount", 0);
        canceled.putArray("cancels").addObject().put("cancelStatus","DONE").put("cancelAmount",108000);
        when(toss.lookup(anyLong(), any())).thenReturn(canceled);
        assertEquals("CANCELED", service.reconcile(1L, 2L).getStatus());
        assertEquals("CANCEL", orders.get(1L).getMembershipUser().getStatus());
        assertEquals(1234, free.getBalance());
        assertEquals(free.getPeriodStart().plusMonths(1), free.getPeriodEnd());
        assertTrue(paid.getPeriodEnd().isBefore(start.plusMonths(1)));
        verify(balances, never()).save(any());
        service.cancel(1L, 1L);
        verify(toss).cancel(anyLong(), any(), any());
    }

    @Test
    void settingsAndEncryption() {
        MockEnvironment env = new MockEnvironment();
        TossGateway gateway = new TossGateway(env, json);
        assertFalse(gateway.enabled(1L));
        byte[] key = new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        env.setProperty("TOSS_BILLING_ENCRYPTION_KEY", Base64.getEncoder().encodeToString(key));
        env.setProperty("TOSS_TEST_MEMBER_IDS", "1");
        env.setProperty("payment.toss.base-url", "https://api.tosspayments.com");
        env.setProperty("payment.toss.mode", "TEST");
        env.setProperty("payment.toss.secret-key", "live_" + UUID.randomUUID());
        assertFalse(gateway.enabled(1L));
        env.setProperty("payment.toss.secret-key", "test_sk_" + UUID.randomUUID());
        assertTrue(gateway.enabled(1L));
        assertFalse(gateway.enabled(2L));
        String encrypted = gateway.protect(1L, "opaque", true);
        assertEquals("opaque", gateway.protect(1L, encrypted, false));
        env.setProperty("payment.toss.mode", "LIVE");
        assertFalse(gateway.enabled(1L));
    }

    @Test
    void registerOnceAndRejectForeignCustomer() {
        when(db.update(startsWith("UPDATE toss_test_registration"), anyString(), anyString(), eq(1L),
                any(LocalDateTime.class))).thenReturn(1, 0);
        ObjectNode response = json.createObjectNode().put("customerKey", "customer")
                .put("method", "카드").put("billingKey", "opaque");
        response.putObject("card").put("issuerCode", "41").put("number", "******12*4");
        when(toss.issue(1L, "customer", "single")).thenReturn(response);
        when(toss.protect(1L, "opaque", true)).thenReturn("encrypted");
        when(cards.findByMember_MemberIdAndStatusAndDeletedAtIsNullOrderByIsDefaultDescCardIdDesc(1L, "ACTIVE"))
                .thenReturn(List.of());
        when(cards.saveAndFlush(any())).thenAnswer(call -> {
            Card saved = call.getArgument(0);
            assertEquals("신한카드", saved.getCardName());
            assertEquals("12*4", saved.getLast());
            assertTrue(saved.getIsDefault());
            assertEquals("encrypted", saved.getBillingKeyEncrypted());
            assertFalse(json.writeValueAsString(saved.toDto()).contains("encrypted"));
            saved.setCardId(8L);
            return saved;
        });
        assertThrows(ResponseStatusException.class, () -> billing.finish(1L, "registration", "other", "single"));
        assertEquals(8L, billing.finish(1L, "registration", "customer", "single"));
        assertThrows(ResponseStatusException.class, () -> billing.finish(1L, "registration", "customer", "single"));
        verify(toss).issue(anyLong(), anyString(), anyString());
        verify(cards).saveAndFlush(any());
    }

    @Test
    void invalidRegistrationResponsesNeverSaveCard() {
        when(db.update(startsWith("UPDATE toss_test_registration"), anyString(), anyString(), eq(1L),
                any(LocalDateTime.class))).thenReturn(0, 1, 1);
        when(toss.issue(anyLong(), anyString(), anyString()))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY))
                .thenReturn(json.createObjectNode().put("customerKey", "other"));
        for (String key : List.of("expired", "error", "mismatched")) {
            assertThrows(ResponseStatusException.class, () -> billing.finish(1L, key, "customer", key));
        }
        verify(cards, never()).saveAndFlush(any());
        verify(toss, times(2)).issue(anyLong(), anyString(), anyString());
    }

    @Test
    void defaultAndSoftDelete() {
        Card second = Card.builder().cardId(8L).member(member).isDefault(false)
                .billingKeyEncrypted("toss-test:v1:second").build();
        Card legacy = Card.builder().cardId(9L).member(member).billingKeyEncrypted("virtual").build();
        when(cards.findByMember_MemberIdAndStatusAndDeletedAtIsNullOrderByIsDefaultDescCardIdDesc(1L, "ACTIVE"))
                .thenReturn(List.of(card, second, legacy));
        var current = MembershipUser.builder().card(card).status("SUCCESS").autoPayment(true)
                .endAt(BillingCards.now().plusMonths(1)).nextPayAt(BillingCards.now().plusMonths(1)).build();
        when(users.findByMember_MemberIdOrderByMembershipUserIdDesc(1L)).thenReturn(List.of(current));
        assertThrows(ResponseStatusException.class, () -> billing.manage(1L, 7L, true));
        assertThrows(ResponseStatusException.class, () -> billing.manage(1L, 9L, false));
        assertThrows(ResponseStatusException.class, () -> billing.manage(1L, 99L, true));
        billing.manage(1L, 8L, false);
        assertTrue(second.getIsDefault());
        assertFalse(card.getIsDefault());
        assertSame(second, current.getCard());
        billing.manage(1L, 7L, true);
        assertNotNull(card.getDeletedAt());
        verify(cards, never()).delete(any());
    }

    @Test
    void expiredFirstPeriodBlocksRefundEvenIfUnused() {
        service.purchase(1L, request);
        MembershipHistory order = orders.get(1L);
        LocalDateTime old = BillingCards.now().minusMonths(2);
        order.setPeriodStart(old);
        order.getMembershipUser().setStartAt(old);
        assertThrows(ResponseStatusException.class, () -> service.cancel(1L, 1L));
        verify(toss, never()).cancel(anyLong(), any(), any());
    }

    @Test
    void cancelledOrderRestoresOriginalFreePeriodWithoutAnotherGrant() {
        var today = BillingCards.now();
        var start = today.withDayOfMonth(1).toLocalDate().atStartOfDay();
        var free = CreditBalance.builder().freeWallet(true).periodStart(start).periodEnd(start.plusMonths(1))
                .balance(1570).granted(2000).build();
        var ledger = new ArrayList<CreditBalance>();
        ledger.add(free);
        when(balances.findByMember_MemberIdAndFreeWalletTrue(1L)).thenReturn(Optional.of(free));
        var active = new ArrayList<MembershipUser>();
        when(users.findByMember_MemberIdOrderByMembershipUserIdDesc(1L)).thenReturn(active);
        when(users.save(any())).thenAnswer(call -> {
            MembershipUser u = call.getArgument(0);
            active.add(u);
            return u;
        });
        when(balances.findByMember_MemberIdOrderByPeriodStartDesc(1L)).thenReturn(ledger);
        when(balances.findByMember_MemberIdAndPeriodStart(eq(1L), any())).thenAnswer(call ->
                ledger.stream().filter(b -> b.getPeriodStart().equals(call.getArgument(1))).findFirst());
        when(balances.save(any())).thenAnswer(call -> {
            CreditBalance b = call.getArgument(0);
            if (!ledger.contains(b)) {
                b.setCreditBalanceId(5L);
                ledger.add(b);
            }
            return b;
        });
        when(plans.findByTypeAndDurationMonthsAndIsUseTrue("FREE", 1))
                .thenReturn(Optional.of(Membership.builder().type("FREE").monthlyCredits(2000).build()));
        CreditService realCredits = new com.nabi.service.credit.CreditServiceImpl(members, plans, users, balances, usages);
        var flow = new MembershipPaymentServiceImpl(plans, users, history, realCredits, balances, usages, billing,
                toss, tx, new PaymentQueryServiceImpl(cards, history), mock(EntityManager.class));
        var purchase = flow.purchase(1L, request);
        assertEquals(start.plusMonths(1), free.getPeriodEnd());
        assertEquals(10000, ledger.get(1).getGranted());
        var canceled = approved().put("status", "CANCELED").put("balanceAmount", 0);
        canceled.putArray("cancels").addObject().put("cancelStatus","DONE").put("cancelAmount",108000);
        when(toss.cancel(anyLong(), anyString(), anyString())).thenReturn(canceled);
        assertEquals("CANCELED", flow.cancel(1L, 1L).getStatus());
        assertSame(free, realCredits.ensureCurrentCredit(1L, BillingCards.now()));
        assertEquals(1570, free.getBalance());
        assertEquals(start.plusMonths(1), free.getPeriodEnd());
        verify(usages, times(1)).save(any());
    }

    @Test
    void cancelledAndExpiredEntriesDoNotGrantLoginOrPlannerAccess() {
        var login = new com.nabi.service.auth.MemberServiceImpl();
        var planner = new com.nabi.service.plan.PlanMembershipServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(login, "membershipUserRepository", users);
        org.springframework.test.util.ReflectionTestUtils.setField(planner, "membershipUserRepository", users);
        var now = BillingCards.now();
        var cancelled = MembershipUser.builder().membership(plan).status("CANCEL")
                .startAt(now.minusMonths(1)).endAt(now.plusMonths(2)).build();
        var expired = MembershipUser.builder().membership(plan).status("SUCCESS")
                .startAt(now.minusMonths(2)).endAt(now.minusMonths(1)).build();
        var subscribed = MembershipUser.builder().membership(plan).status("SUCCESS").membershipUserId(22L)
                .startAt(now.minusDays(1)).endAt(now.plusDays(2)).cancelAt(now).autoPayment(false).build();
        when(users.findByMember_MemberIdOrderByMembershipUserIdDesc(1L)).thenReturn(List.of(cancelled, expired));
        assertNull(login.membershipUser(1L));
        assertFalse(planner.isPremium(1L));
        when(users.findByMember_MemberIdOrderByMembershipUserIdDesc(1L))
                .thenReturn(List.of(cancelled, expired, subscribed));
        assertEquals(22L, login.membershipUser(1L).getMembershipUserId());
        assertTrue(planner.isPremium(1L));
    }

    @Test
    void definiteCancelRejectionRetainsSubscription() {
        var start = service.purchase(1L, request).getPeriodStart();
        var paid = CreditBalance.builder().periodStart(start).periodEnd(start.plusMonths(1))
                .creditBalanceId(3L).balance(10000).granted(10000).build();
        when(balances.findByMember_MemberIdAndPeriodStart(1L, start)).thenReturn(Optional.of(paid));
        when(toss.cancel(anyLong(), any(), any())).thenThrow(new TossGateway.Declined());
        assertThrows(TossGateway.Declined.class, () -> service.cancel(1L, 1L));
        assertEquals("SUCCESS", orders.get(1L).getMembershipUser().getStatus());
        assertEquals("SUCCESS", orders.get(1L).getStatus());
        assertEquals("FAILED", orders.get(2L).getStatus());
        verify(credits).ensureCurrentCredit(eq(1L), any());
    }

    @Test
    void pendingRefundRecoversAfterLocalFailure() {
        var start = service.purchase(1L, request).getPeriodStart();
        var paid = CreditBalance.builder().periodStart(start).periodEnd(start.plusMonths(1))
                .creditBalanceId(3L).balance(10000).granted(10000).build();
        when(balances.findByMember_MemberIdAndPeriodStart(1L, start)).thenReturn(Optional.of(paid));
        var canceled = approved().put("status", "CANCELED").put("balanceAmount", 0);
        canceled.putArray("cancels").addObject().put("cancelStatus","DONE").put("cancelAmount",108000);
        when(toss.cancel(anyLong(), any(), any())).thenAnswer(call -> {
            doThrow(new IllegalStateException()).doReturn(Optional.of(member)).when(members).findByIdForUpdate(1L);
            return canceled;
        });
        assertThrows(IllegalStateException.class, () -> service.cancel(1L, 1L));
        assertEquals("PENDING", orders.get(2L).getStatus());
        when(toss.lookup(anyLong(), anyString())).thenReturn(canceled);
        assertEquals("CANCELED", service.reconcile(1L, 2L).getStatus());
        verify(toss).cancel(anyLong(), any(), any());
    }
}
