package com.nabi;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.entity.*;
import com.nabi.repository.*;
import com.nabi.service.credit.CreditService;
import com.nabi.service.credit.CreditServiceImpl;
import com.nabi.service.membership.MembershipServiceImpl;

// 스프링 컨텍스트를 띄우지 않고 저장소와 결제 이력을 모두 모의 처리한다.
class MembershipPeriodTest {
    private final MemberRepository members = mock(MemberRepository.class);
    private final MembershipRepository plans = mock(MembershipRepository.class);
    private final MembershipUserRepository users = mock(MembershipUserRepository.class);
    private final MembershipHistoryRepository payments = mock(MembershipHistoryRepository.class);
    private final CreditService credits = mock(CreditService.class);
    private final MembershipServiceImpl subscriptions =
            new MembershipServiceImpl(members, plans, users, mock(FeaturePolicyRepository.class), credits);
    private final Membership monthly = plan(1, 19800);

    private Membership plan(int months, int price) {
        return Membership.builder().membershipId((long) months).durationMonths(months)
                .price(price).monthlyCredits(10000).type("PREMIUM").isUse(true).build();
    }

    @BeforeEach
    void setup() {
        Member member = Member.builder().memberId(1L).status("ACTIVE").build();
        when(members.findByIdForUpdate(1L)).thenReturn(Optional.of(member));
        when(plans.findByTypeAndDurationMonthsAndIsUseTrue("PREMIUM", 1))
                .thenReturn(Optional.of(monthly));
    }

    private MembershipUser active(Membership product, LocalDateTime start) {
        LocalDateTime end = start.plusMonths(product.getDurationMonths());
        MembershipUser current = MembershipUser.builder().membership(product)
                .status("SUCCESS").startAt(start).endAt(end).nextPayAt(end).autoPayment(true).build();
        when(users.findByMember_MemberIdOrderByMembershipUserIdDesc(1L)).thenReturn(List.of(current));
        return current;
    }

    @Test
    void reservationAndCancellationDoNotChangePaidPeriod() {
        var current = active(monthly, LocalDateTime.now(ZoneId.of("Asia/Seoul")).minusDays(1));
        var end = current.getEndAt();
        var next = plan(12, 198000);
        when(plans.findById(12L)).thenReturn(Optional.of(next));
        subscriptions.changeMembershipPeriod(1L, 12L);
        assertSame(next, current.getNextMembership());
        assertEquals(end, current.getNextPayAt());
        subscriptions.changeMembershipPeriod(1L, 1L);
        assertNull(current.getNextMembership());
        assertThrows(ResponseStatusException.class, () -> subscriptions.changeMembershipPeriod(1L, 1L));
        subscriptions.changeMembershipPeriod(1L, 12L);
        subscriptions.cancelMembership(1L);
        assertNull(current.getNextMembership());
        assertNull(current.getNextPayAt());
        assertFalse(current.getAutoPayment());
        assertSame(monthly, current.getMembership());
        assertEquals(end, current.getEndAt());
        assertThrows(ResponseStatusException.class, () -> subscriptions.changeMembershipPeriod(1L, 12L));
        verifyNoInteractions(payments, credits);
    }

    @Test
    void signupGrantIsRecordedOnceAndSpentWalletStaysEmpty() {
        var balances = mock(CreditBalanceRepository.class);
        var history = mock(CreditHistoryRepository.class);
        var service = new CreditServiceImpl(members, plans, users, balances, history);
        when(plans.findByTypeAndDurationMonthsAndIsUseTrue("FREE", 1))
                .thenReturn(Optional.of(Membership.builder().monthlyCredits(2000).build()));
        when(balances.save(any())).thenAnswer(call -> {
            com.nabi.entity.CreditBalance wallet = call.getArgument(0);
            when(balances.findByMember_MemberIdAndFreeWalletTrue(1L)).thenReturn(Optional.of(wallet));
            return wallet;
        });
        service.grantSignupCredit(1L, true);
        var wallet = service.ensureCurrentCredit(1L, LocalDateTime.now());
        assertEquals(2000, wallet.getBalance());
        wallet.setBalance(0);
        service.grantSignupCredit(1L, true);
        assertEquals(0, service.ensureCurrentCredit(1L, LocalDateTime.now().plusYears(1)).getBalance());
        verify(history).save(any());
    }

    @Test
    void legacyAccountWithoutLedgerStartsAtZero() {
        var balances = mock(CreditBalanceRepository.class);
        var history = mock(CreditHistoryRepository.class);
        when(balances.save(any())).thenAnswer(call -> call.getArgument(0));
        var service = new CreditServiceImpl(members, plans, users, balances, history);
        assertEquals(0, service.ensureCurrentCredit(1L, LocalDateTime.now()).getBalance());
        verifyNoInteractions(history);
    }

    @ParameterizedTest
    @CsvSource({"2024-01-31T09:00,6,108000,2024-07-31T09:00",
                "2024-02-29T09:00,12,198000,2025-02-28T09:00",
                "2023-08-31T09:00,6,108000,2024-02-29T09:00"})
    void monthlyGrantUntilExpiry(LocalDateTime start, int months, int price, LocalDateTime end) {
        var current = active(plan(months, price), start);
        assertEquals(end, current.getEndAt());
        var balances = mock(CreditBalanceRepository.class);
        var history = mock(CreditHistoryRepository.class);
        var service = new CreditServiceImpl(members, plans, users, balances, history);
        when(balances.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        for (int i = 0; i < months; i++) {
            var date = start.plusMonths(i);
            var balance = service.ensureCurrentCredit(1L, date);
            assertEquals(10000, balance.getBalance());
            assertEquals(date, balance.getPeriodStart());
            assertEquals(start.plusMonths(i + 1), balance.getPeriodEnd());
            balance.setBalance(50);
            when(balances.findByMember_MemberIdAndPeriodStart(1L, date)).thenReturn(Optional.of(balance));
            assertEquals(50, service.ensureCurrentCredit(1L, balance.getPeriodEnd().minusSeconds(1)).getBalance());
        }
        verify(history, times(months)).save(any());
        when(plans.findByTypeAndDurationMonthsAndIsUseTrue("FREE", 1))
                .thenReturn(Optional.of(Membership.builder().type("FREE").monthlyCredits(2000).build()));
        var free = com.nabi.entity.CreditBalance.builder().freeWallet(true).balance(1570).build();
        when(balances.findByMember_MemberIdAndFreeWalletTrue(1L)).thenReturn(Optional.of(free));
        assertEquals(1570, service.ensureCurrentCredit(1L, end).getBalance());
        assertSame(free, service.ensureCurrentCredit(1L, end.plusMonths(3)));
        verify(history, times(months)).save(any());
    }
}
