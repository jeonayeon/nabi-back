package com.nabi;

import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.server.ResponseStatusException;
import com.nabi.entity.*;
import com.nabi.repository.*;
import com.nabi.service.credit.*;
import com.nabi.service.plan.PlanCreditException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CreditAccessPolicyTest {
    @ParameterizedTest
    @CsvSource({"50,15,35","15,15,0","14,15,-1","0,15,-1","0,0,0"})
    void accessDependsOnBalance(int available, int cost, int expected) {
        var member = Member.builder().memberId(1L).status("ACTIVE").build();
        var wallet = CreditBalance.builder().member(member).balance(available).build();
        var members = mock(MemberRepository.class);
        var credits = mock(CreditService.class);
        var history = mock(CreditHistoryRepository.class);
        var policies = mock(FeaturePolicyRepository.class);
        var payments = mock(MembershipHistoryRepository.class);
        var service = new CreditUsageServiceImpl(credits, members, payments, history, policies);
        String code = "AI_LEVEL_TEST_ANALYSIS";
        when(members.findByIdForUpdate(1L)).thenReturn(Optional.of(member));
        when(credits.ensureCurrentCredit(eq(1L), any())).thenReturn(wallet);
        when(policies.findById(code)).thenReturn(Optional.of(FeaturePolicy.builder()
                .featureCode(code).freeEnabled(false).isEnabled(true).creditCost(cost).unit("REQUEST").build()));
        if (expected < 0) {
            var error = assertThrows(PlanCreditException.class, () -> service.reserve(1L, code, 1, "test"));
            assertEquals(cost - available, error.toBody().get("shortfall"));
            assertEquals(available, wallet.getBalance());
            verify(history, never()).saveAndFlush(any());
        } else {
            assertEquals(expected, service.reserve(1L, code, 1, "test").getRemainingCredits());
            when(history.existsByEventKey("USE:1:test")).thenReturn(true);
            assertThrows(ResponseStatusException.class, () -> service.reserve(1L, code, 1, "test"));
            verify(history).saveAndFlush(any());
        }
    }
}
