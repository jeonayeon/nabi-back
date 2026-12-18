
package com.nabi.service.membership;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.MembershipHistoryDto;
import com.nabi.dto.membership.MembershipPaymentRequestDto;

import com.nabi.entity.Member;
import com.nabi.entity.Membership;
import com.nabi.entity.MembershipUser;
import com.nabi.entity.MembershipHistory;

import com.nabi.repository.MemberRepository;
import com.nabi.repository.MembershipRepository;
import com.nabi.repository.MembershipUserRepository;
import com.nabi.repository.MembershipHistoryRepository;

import com.nabi.service.credit.CreditService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MembershipPaymentServiceImpl
        implements MembershipPaymentService {

    private final MemberRepository memberRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipUserRepository membershipUserRepository;
    private final MembershipHistoryRepository membershipHistoryRepository;

    private final CreditService creditService;

    private static final ZoneId KST =
            ZoneId.of("Asia/Seoul");

    private static final String PREMIUM = "PREMIUM";

    // 기본값은 비활성화
    @Value("${nabi.payment.test-enabled:false}")
    private boolean testPaymentEnabled;

    // ========================================
    // 1. 개발 전용 테스트 결제
    // ========================================

    @Override
    @Transactional
    public MembershipHistoryDto testPayment(
            Long memberId,
            MembershipPaymentRequestDto request) {

        // 1-1. 테스트 결제 활성화 확인
        if (!testPaymentEnabled) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "테스트 결제가 비활성화되어 있습니다.");
        }

        // 1-2. 요청 정보 검증
        validateRequest(request);

        // 1-3. 회원 확인 및 동시 요청 잠금
        Member member = memberRepository
                .findByIdForUpdate(memberId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "존재하지 않는 회원입니다."));

        // 비활성 회원 결제 방지
        if (!"ACTIVE".equals(member.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "결제할 수 없는 회원입니다.");
        }

        String idempotencyKey =
                UUID.fromString(
                        request.getIdempotencyKey()
                ).toString();

        // ========================================
        // 2. 중복 결제 확인
        // ========================================

        MembershipHistory existingHistory =
                membershipHistoryRepository
                        .findByIdempotencyKey(idempotencyKey)
                        .orElse(null);

        if (existingHistory != null) {

            // 동일 요청인지 확인
            boolean sameRequest =
                    Objects.equals(
                            existingHistory.getMember().getMemberId(),
                            memberId
                    )
                    && Objects.equals(
                            existingHistory.getMembership().getMembershipId(),
                            request.getMembershipId()
                    )
                    && Objects.equals(
                            existingHistory.getAmount(),
                            request.getAmount()
                    )
                    && "TEST".equals(existingHistory.getPayType())
                    && "SUCCESS".equals(existingHistory.getStatus());

            if (!sameRequest) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "이미 사용된 결제 요청 식별키입니다.");
            }

            // 동일 요청이면 기존 결제 결과 반환
            return existingHistory.toDto();
        }

        // DB의 DATETIME(6) 정밀도에 맞춤
        LocalDateTime now =
                LocalDateTime.now(KST)
                        .truncatedTo(ChronoUnit.MICROS);

        // ========================================
        // 3. 기존 프리미엄 이용권 확인
        // ========================================

        boolean activePremium =
                membershipUserRepository
                        .findByMember_MemberIdOrderByMembershipUserIdDesc(
                                memberId)
                        .stream()
                        .anyMatch(item ->

                                item.getMembership() != null

                                && PREMIUM.equals(
                                        item.getMembership().getType())

                                && "SUCCESS".equals(item.getStatus())

                                && item.getStartAt() != null

                                && !item.getStartAt().isAfter(now)

                                && item.getEndAt() != null

                                && item.getEndAt().isAfter(now)
                        );

        // 이용 중인 프리미엄 중복 구매 방지
        if (activePremium) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "이미 이용 중인 프리미엄 이용권이 있습니다.");
        }

        // ========================================
        // 4. 결제 요금제 검증
        // ========================================

        Membership membership =
                membershipRepository
                        .findById(request.getMembershipId())
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "존재하지 않는 요금제입니다."));

        if (!PREMIUM.equals(membership.getType())
                || !Boolean.TRUE.equals(membership.getIsUse())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "결제할 수 없는 요금제입니다.");
        }

        if (membership.getDurationMonths() == null
                || membership.getDurationMonths() <= 0
                || membership.getPrice() == null
                || membership.getPrice() <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "올바르지 않은 요금제 정보입니다.");
        }

        // 클라이언트와 서버의 결제 금액 비교
        if (!Objects.equals(
                membership.getPrice(),
                request.getAmount())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "결제 금액이 변경되었습니다. 요금제를 다시 확인해 주세요.");
        }

        // ========================================
        // 5. 이용권 사용 기간 계산
        // ========================================

        LocalDateTime startAt = now;

        LocalDateTime endAt =
                startAt.plusMonths(
                        membership.getDurationMonths());

        // ========================================
        // 6. 프리미엄 이용권 등록
        // ========================================

        MembershipUser membershipUser =
                MembershipUser.builder()

                        .member(member)

                        .membership(membership)

                        .startAt(startAt)

                        .endAt(endAt)

                        // 테스트용 다음 결제 예정일
                        .nextPayAt(endAt)

                        .status("SUCCESS")

                        // 정기결제 예약 상태만 시뮬레이션
                        .autoPayment(true)

                        .autoPoint(false)

                        .build();

        membershipUser =
                membershipUserRepository.save(
                        membershipUser);

        // ========================================
        // 7. 테스트 결제 내역 저장
        // ========================================

        String orderNo =
                "TEST-" + UUID.randomUUID();

        MembershipHistory history =
                MembershipHistory.builder()

                        .member(member)

                        .membershipUser(membershipUser)

                        .membership(membership)

                        .type("PURCHASE")

                        .orderNo(orderNo)

                        // 실제 DB의 요금제 가격 사용
                        .amount(membership.getPrice())

                        .usePoint(0)

                        // 실제 PG 결제와 구분
                        .payType("TEST")

                        .status("SUCCESS")

                        .periodStart(startAt)

                        .periodEnd(endAt)

                        .paidAt(now)

                        .idempotencyKey(idempotencyKey)

                        .build();

        history =
                membershipHistoryRepository.saveAndFlush(
                        history);

        // ========================================
        // 8. 프리미엄 크레딧 지급
        // ========================================

        creditService.ensureCurrentCredit(
                memberId,
                now);

        // ========================================
        // 9. 결제 결과 반환
        // ========================================

        return history.toDto();
    }

    // ========================================
    // 10. 결제 요청 데이터 검증
    // ========================================

    private void validateRequest(
            MembershipPaymentRequestDto request) {

        if (request == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "결제 요청 정보가 없습니다.");
        }

        if (request.getMembershipId() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "요금제를 선택해 주세요.");
        }

        if (request.getAmount() == null
                || request.getAmount() <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "올바르지 않은 결제 금액입니다.");
        }

        if (!Boolean.TRUE.equals(
                request.getPaymentAgreed())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "테스트 결제에 동의해 주세요.");
        }

        if (!Boolean.TRUE.equals(
                request.getTermsAgreed())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "이용 정책을 확인해 주세요.");
        }

        String key = request.getIdempotencyKey();

        if (key == null || key.length() != 36) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "결제 요청 식별키가 올바르지 않습니다.");
        }

        try {

            UUID.fromString(key);

        } catch (IllegalArgumentException e) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "결제 요청 식별키가 올바르지 않습니다.");
        }
    }
}
