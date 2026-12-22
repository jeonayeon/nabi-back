package com.nabi.service.credit;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.entity.CreditBalance;
import com.nabi.entity.CreditHistory;
import com.nabi.entity.Member;
import com.nabi.entity.Membership;
import com.nabi.entity.MembershipUser;
import com.nabi.repository.CreditBalanceRepository;
import com.nabi.repository.CreditHistoryRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.MembershipRepository;
import com.nabi.repository.MembershipUserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CreditServiceImpl implements CreditService {

    private final MemberRepository memberRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipUserRepository membershipUserRepository;
    private final CreditBalanceRepository creditBalanceRepository;
    private final CreditHistoryRepository creditHistoryRepository;

    private static final String FREE = "FREE";
    private static final String PREMIUM = "PREMIUM";

    // ========================================
    // 1. 현재 크레딧 조회 및 최초 지급·갱신
    // ========================================

    @Override
    @Transactional
    public CreditBalance ensureCurrentCredit(
            Long memberId,
            LocalDateTime now) {

        // 동일 회원의 동시 지급 요청 방지
        Member member = memberRepository
                .findByIdForUpdate(memberId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "존재하지 않는 회원입니다."));

        List<MembershipUser> memberships =
                membershipUserRepository
                .findByMember_MemberIdOrderByMembershipUserIdDesc(
                        memberId);

        // 현재 유효한 프리미엄 이용권 조회
        MembershipUser activePremium = memberships.stream()
                .filter(item -> isPaidPremium(item))
                .filter(item -> !item.getStartAt().isAfter(now))
                .filter(item -> item.getEndAt().isAfter(now))
                .findFirst()
                .orElse(null);

        boolean premium = activePremium != null;

        Membership membership;

        LocalDateTime periodStart;
        LocalDateTime periodEnd;

        // ========================================
        // 2. 프리미엄 크레딧 사용 기간 계산
        // ========================================

        if (premium) {

            membership = activePremium.getMembership();

            LocalDateTime anchor =
                    activePremium.getStartAt();

            long months = ChronoUnit.MONTHS.between(
                    YearMonth.from(anchor),
                    YearMonth.from(now));

            // 최초 구매일을 기준으로 월별 갱신일 계산
            periodStart = anchor.plusMonths(months);

            if (periodStart.isAfter(now)) {

                months--;

                periodStart = anchor.plusMonths(months);
            }

            periodEnd = anchor.plusMonths(months + 1);

            // 이용권 만료일을 초과하지 않도록 제한
            if (periodEnd.isAfter(activePremium.getEndAt())) {

                periodEnd = activePremium.getEndAt();
            }

        } else {

            return creditBalanceRepository.findByMember_MemberIdAndFreeWalletTrue(memberId)
                    .orElseGet(() -> {
                        if (!creditBalanceRepository.findByMember_MemberIdOrderByPeriodStartDesc(memberId).isEmpty())
                            throw new IllegalStateException("기존 무료 잔액의 전환 확인이 필요합니다.");
                        return saveFreeWallet(member, now, 0);
                    });

        }

        // ========================================
        // 4. 이미 지급한 크레딧 확인
        // ========================================

        CreditBalance existing = creditBalanceRepository
                .findByMember_MemberIdAndPeriodStart(
                        memberId, periodStart)
                .orElse(null);

        if (existing != null) {

            // 월 지급 정책 상향 시 현재 기간 차액만 지급 (사용 이력 보존)
            int targetGrant = membership.getMonthlyCredits();
            int currentGrant = existing.getGranted();

            if (targetGrant > currentGrant) {
                int additional = targetGrant - currentGrant;
                int newBalance = Math.addExact(existing.getBalance(), additional);

                existing.setGranted(targetGrant);
                existing.setBalance(newBalance);
                CreditBalance saved = creditBalanceRepository.save(existing);

                // 회원 잠금 + 지급량 갱신으로 재조회 시 중복 지급 방지
                creditHistoryRepository.save(
                    CreditHistory.builder()
                        .creditBalance(saved)
                        .type("GRANT")
                        .amount(additional)
                        .balance(newBalance)
                        .eventKey("GRANT:POLICY:" + memberId + ":"
                                + periodStart + ":" + targetGrant)
                        .build()
                );

                return saved;
            }

            return existing;
        }

        // ========================================
        // 5. 이전 크레딧 사용 기간 종료
        // ========================================

        List<CreditBalance> previousBalances =
                creditBalanceRepository
                .findByMember_MemberIdOrderByPeriodStartDesc(
                        memberId);

        for (CreditBalance previous : previousBalances) {

            if (!Boolean.TRUE.equals(previous.getFreeWallet())
                    && previous.getPeriodStart().isBefore(periodStart)
                    && previous.getPeriodEnd().isAfter(periodStart)) {

                previous.setPeriodEnd(periodStart);

                creditBalanceRepository.save(previous);
            }
        }

        // ========================================
        // 6. 신규 크레딧 지급
        // ========================================

        int granted = membership.getMonthlyCredits();

        CreditBalance credit = CreditBalance.builder()
                .member(member)
                .periodStart(periodStart)
                .periodEnd(periodEnd)
                .granted(granted)
                .balance(granted)
                .build();

        CreditBalance savedCredit =
                creditBalanceRepository.save(credit);

        // ========================================
        // 7. 크레딧 지급 이력 저장
        // ========================================

        String eventKey =
                "GRANT:" + memberId + ":" + periodStart;

        CreditHistory history = CreditHistory.builder()
                .creditBalance(savedCredit)
                .type("GRANT")
                .amount(granted)
                .balance(granted)
                .eventKey(eventKey)
                .build();

        creditHistoryRepository.save(history);

        return savedCredit;
    }

    // ========================================
    // 8. 정상 결제된 프리미엄 이용권 확인
    // ========================================

    @Override
    @Transactional
    public void grantSignupCredit(
            Long memberId, boolean firstSignup) {

        // 동일 회원의 동시 지급 요청 방지
        Member member = memberRepository
                .findByIdForUpdate(memberId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "존재하지 않는 회원입니다."));

        // 기존 무료 지갑이 있으면 추가 지급하지 않음
        if (creditBalanceRepository
                .findByMember_MemberIdAndFreeWalletTrue(memberId)
                .isPresent()) {
            return;
        }

        String eventKey = "SIGNUP:" + memberId;

        if (creditHistoryRepository
                .findByEventKey(eventKey)
                .isPresent()) {

            throw new IllegalStateException(
                    "최초 지급 이력과 무료 크레딧 지갑의 정합성 확인이 필요합니다.");
        }

        if (!creditBalanceRepository
                .findByMember_MemberIdOrderByPeriodStartDesc(memberId)
                .isEmpty()) {

            throw new IllegalStateException(
                    "기존 크레딧 잔액의 전환 확인이 필요합니다.");
        }

        // 최초 가입: 무료 이용권 설정값 지급
        // 재가입: 0C
        int grant = firstSignup
                ? membershipRepository
                    .findByTypeAndDurationMonthsAndIsUseTrue(FREE, 1)
                    .orElseThrow(() -> new IllegalStateException(
                            "무료 이용권이 등록되지 않았습니다."))
                    .getMonthlyCredits()
                : 0;

        LocalDateTime start =
                LocalDateTime.now(java.time.ZoneId.of("Asia/Seoul"));

        // 신규 및 재가입 회원 모두 무료 지갑 생성
        CreditBalance wallet =
                saveFreeWallet(member, start, grant);

        // 실제 크레딧 지급이 있는 경우에만 지급 이력 저장
        if (grant > 0) {
            creditHistoryRepository.save(
                    CreditHistory.builder()
                            .creditBalance(wallet)
                            .type("GRANT")
                            .amount(grant)
                            .balance(grant)
                            .eventKey(eventKey)
                            .build()
            );
        }
    }

    private CreditBalance saveFreeWallet(Member member, LocalDateTime start, int grant) {
        return creditBalanceRepository.save(CreditBalance.builder()
                .member(member).freeWallet(true).periodStart(start)
                .periodEnd(LocalDateTime.of(9999, 12, 31, 0, 0))
                .granted(grant).balance(grant).build());

    }

    private boolean isPaidPremium(MembershipUser item) {

        return item.getMembership() != null

                && PREMIUM.equals(
                        item.getMembership().getType())

                && "SUCCESS".equals(item.getStatus())

                && item.getStartAt() != null

                && item.getEndAt() != null

                && item.getEndAt().isAfter(item.getStartAt());
    }
}
