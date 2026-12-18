
package com.nabi.service.credit;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.credit.CreditUsageDto;

import com.nabi.entity.Member;
import com.nabi.entity.CreditBalance;
import com.nabi.entity.CreditHistory;
import com.nabi.entity.FeaturePolicy;

import com.nabi.repository.MemberRepository;
import com.nabi.repository.MembershipUserRepository;
import com.nabi.repository.CreditHistoryRepository;
import com.nabi.repository.FeaturePolicyRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CreditUsageServiceImpl
        implements CreditUsageService {

    private final CreditService creditService;

    private final MemberRepository memberRepository;

    private final MembershipUserRepository
            membershipUserRepository;

    private final CreditHistoryRepository
            creditHistoryRepository;

    private final FeaturePolicyRepository
            featurePolicyRepository;

    private static final ZoneId KST =
            ZoneId.of("Asia/Seoul");

    private static final String USE = "USE";

    private static final String COMPLETE = "COMPLETE";

    private static final String REFUND = "REFUND";

    // ========================================
    // 1. AI 기능 사용 전 크레딧 선차감
    // ========================================

    @Override
    @Transactional(
        propagation = Propagation.REQUIRES_NEW
    )
    public CreditUsageDto reserve(
            Long memberId,
            String featureCode,
            int quantity,
            String requestKey) {

        validateRequestKey(requestKey);

        if (quantity <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "AI 사용 수량이 올바르지 않습니다.");
        }

        // 회원 단위 잠금
        Member member = lockMember(memberId);

        // 활성 회원 여부 검증
        if (!"ACTIVE".equals(member.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "현재 AI 기능을 사용할 수 없는 회원입니다.");
        }

        LocalDateTime now =
                LocalDateTime.now(KST)
                        .truncatedTo(ChronoUnit.MICROS);

        String eventKey =
                makeEventKey(
                        USE,
                        memberId,
                        requestKey);

        // 동일 요청 재실행 방지
        if (creditHistoryRepository
                .existsByEventKey(eventKey)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "이미 처리되었거나 처리 중인 AI 요청입니다.");
        }

        // AI 기능 정책 확인
        FeaturePolicy policy =
                featurePolicyRepository
                        .findById(featureCode)
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.INTERNAL_SERVER_ERROR,
                                        "AI 기능 정책이 등록되지 않았습니다."));

        // AI 기능 정책만 허용
        if (!policy.getFeatureCode()
                .startsWith("AI_")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "AI 크레딧 정책이 아닙니다.");
        }

        // 무료 / 프리미엄 회원 확인
        boolean premium =
                isPremiumMember(
                        memberId,
                        now);

        // 기능 사용 가능 여부 확인
        validateFeaturePolicy(
                policy,
                premium);

        // 사용 단위 검증
        validateQuantity(
                policy,
                quantity);

        // 차감량 확인
        Integer creditCost =
                policy.getCreditCost();

        if (creditCost == null
                || creditCost < 0) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "AI 크레딧 차감 정책이 올바르지 않습니다.");
        }

        int requiredCredits;

        try {

            requiredCredits =
                    Math.multiplyExact(
                            creditCost,
                            quantity);

        } catch (ArithmeticException e) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "요청한 크레딧 사용량이 너무 큽니다.");
        }

        // 현재 크레딧 조회 및 필요 시 지급·갱신
        CreditBalance credit =
                creditService.ensureCurrentCredit(
                        memberId,
                        now);

        // 크레딧 잔액 부족 확인
        if (credit.getBalance() < requiredCredits) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "AI 크레딧이 부족합니다. 남은 크레딧: "
                    + credit.getBalance()
                    + "C, 필요한 크레딧: "
                    + requiredCredits
                    + "C");
        }

        // 크레딧 선차감
        int newBalance =
                credit.getBalance()
                - requiredCredits;

        credit.setBalance(newBalance);

        // 차감 이력 저장
        CreditHistory history =
                CreditHistory.builder()

                        .creditBalance(credit)

                        .aiFn(policy)

                        .type(USE)

                        .amount(-requiredCredits)

                        .balance(newBalance)

                        .eventKey(eventKey)

                        .build();

        creditHistoryRepository
                .saveAndFlush(history);

        return makeResponse(
                history,
                requestKey,
                "RESERVED",
                newBalance);
    }

    // ========================================
    // 2. AI 사용 정상 완료
    // ========================================

    @Override
    @Transactional(
        propagation = Propagation.REQUIRES_NEW
    )
    public CreditUsageDto complete(
            Long memberId,
            String requestKey) {

        validateRequestKey(requestKey);

        lockMember(memberId);

        CreditHistory usage =
                findUsage(
                        memberId,
                        requestKey);

        CreditBalance credit =
                usage.getCreditBalance();

        String completeKey =
                makeEventKey(
                        COMPLETE,
                        memberId,
                        requestKey);

        String refundKey =
                makeEventKey(
                        REFUND,
                        memberId,
                        requestKey);

        // 이미 복구된 요청은 완료 처리 불가
        if (creditHistoryRepository
                .existsByEventKey(refundKey)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "이미 복구된 AI 요청입니다.");
        }

        // 동일 완료 요청 재처리 방지
        if (creditHistoryRepository
                .existsByEventKey(completeKey)) {

            return makeResponse(
                    usage,
                    requestKey,
                    "COMPLETED",
                    credit.getBalance());
        }

        // 완료 이력 저장
        CreditHistory history =
                CreditHistory.builder()

                        .creditBalance(credit)

                        .aiFn(usage.getAiFn())

                        .call(usage.getCall())

                        .type(COMPLETE)

                        .amount(0)

                        .balance(credit.getBalance())

                        .eventKey(completeKey)

                        .build();

        creditHistoryRepository
                .saveAndFlush(history);

        return makeResponse(
                usage,
                requestKey,
                "COMPLETED",
                credit.getBalance());
    }

    // ========================================
    // 3. AI 처리 실패 시 크레딧 복구
    // ========================================

    @Override
    @Transactional(
        propagation = Propagation.REQUIRES_NEW
    )
    public CreditUsageDto refund(
            Long memberId,
            String requestKey) {

        validateRequestKey(requestKey);

        lockMember(memberId);

        CreditHistory usage =
                findUsage(
                        memberId,
                        requestKey);

        // 최초 차감에 사용한 크레딧 잔액
        CreditBalance credit =
                usage.getCreditBalance();

        String refundKey =
                makeEventKey(
                        REFUND,
                        memberId,
                        requestKey);

        String completeKey =
                makeEventKey(
                        COMPLETE,
                        memberId,
                        requestKey);

        // 이미 완료된 정상 요청은 복구 불가
        if (creditHistoryRepository
                .existsByEventKey(completeKey)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "이미 완료된 AI 요청입니다.");
        }

        // 이미 복구한 경우 중복 복구 방지
        if (creditHistoryRepository
                .existsByEventKey(refundKey)) {

            return makeResponse(
                    usage,
                    requestKey,
                    "REFUNDED",
                    credit.getBalance());
        }

        // 최초 차감된 크레딧만 복구
        int refundAmount =
                Math.negateExact(
                        usage.getAmount());

        int newBalance =
                Math.addExact(
                        credit.getBalance(),
                        refundAmount);

        // 최초 지급량 초과 복구 방지
        if (newBalance > credit.getGranted()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "크레딧 복구 금액을 확인할 수 없습니다.");
        }

        credit.setBalance(newBalance);

        // 복구 이력 저장
        CreditHistory history =
                CreditHistory.builder()

                        .creditBalance(credit)

                        .aiFn(usage.getAiFn())

                        .call(usage.getCall())

                        .type(REFUND)

                        .amount(refundAmount)

                        .balance(newBalance)

                        .eventKey(refundKey)

                        .build();

        creditHistoryRepository
                .saveAndFlush(history);

        return makeResponse(
                usage,
                requestKey,
                "REFUNDED",
                newBalance);
    }

    // ========================================
    // 4. 회원 단위 잠금
    // ========================================

    private Member lockMember(Long memberId) {

        if (memberId == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "회원 정보가 없습니다.");
        }

        return memberRepository
                .findByIdForUpdate(memberId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "회원 정보를 찾을 수 없습니다."));
    }

    // ========================================
    // 5. 기존 차감 이력 조회
    // ========================================

    private CreditHistory findUsage(
            Long memberId,
            String requestKey) {

        CreditHistory history =
                creditHistoryRepository

                        .findByEventKey(
                                makeEventKey(
                                        USE,
                                        memberId,
                                        requestKey))

                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "크레딧 차감 이력을 찾을 수 없습니다."));

        if (!USE.equals(history.getType())

                || history.getAmount() == null

                || history.getAmount() > 0

                || !memberId.equals(
                        history.getCreditBalance()
                                .getMember()
                                .getMemberId())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "크레딧 차감 정보가 올바르지 않습니다.");
        }

        return history;
    }

    // ========================================
    // 6. 프리미엄 회원 확인
    // ========================================

    private boolean isPremiumMember(
            Long memberId,
            LocalDateTime now) {

        return membershipUserRepository

                .findByMember_MemberIdOrderByMembershipUserIdDesc(
                        memberId)

                .stream()

                .anyMatch(item ->

                        item.getMembership() != null

                        && "PREMIUM".equals(
                                item.getMembership()
                                        .getType())

                        && "SUCCESS".equals(
                                item.getStatus())

                        && item.getStartAt() != null

                        && item.getEndAt() != null

                        && !item.getStartAt()
                                .isAfter(now)

                        && item.getEndAt()
                                .isAfter(now));
    }

    // ========================================
    // 7. AI 기능 사용 정책 검증
    // ========================================

    private void validateFeaturePolicy(
            FeaturePolicy policy,
            boolean premium) {

        if (!Boolean.TRUE.equals(
                policy.getIsEnabled())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "현재 사용할 수 없는 AI 기능입니다.");
        }

        boolean enabled = premium

                ? Boolean.TRUE.equals(
                        policy.getPremiumEnabled())

                : Boolean.TRUE.equals(
                        policy.getFreeEnabled());

        if (!enabled) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "현재 이용권에서는 사용할 수 없는 AI 기능입니다.");
        }
    }

    // ========================================
    // 8. AI 사용 단위 검증
    // ========================================

    private void validateQuantity(
            FeaturePolicy policy,
            int quantity) {

        String unit = policy.getUnit();

        // 요청 단위 기능은 한 번만 차감
        if ("REQUEST".equals(unit)) {

            if (quantity != 1) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "요청 단위 기능의 사용 수량은 1이어야 합니다.");
            }

            return;
        }

        // 채점 기능은 문항 수에 따라 차감
        if ("QUESTION".equals(unit)) {

            return;
        }

        throw new ResponseStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "지원하지 않는 AI 크레딧 사용 단위입니다.");
    }

    // ========================================
    // 9. 요청 식별키 검증
    // ========================================

    private void validateRequestKey(
            String requestKey) {

        if (requestKey == null

                || requestKey.isBlank()

                || requestKey.length() > 100

                || !requestKey.matches(
                        "[A-Za-z0-9:_-]+")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "AI 요청 식별키가 올바르지 않습니다.");
        }
    }

    // ========================================
    // 10. 이벤트 식별키 생성
    // ========================================

    private String makeEventKey(
            String type,
            Long memberId,
            String requestKey) {

        return type

                + ":"

                + memberId

                + ":"

                + requestKey;
    }

    // ========================================
    // 11. 응답 DTO 변환
    // ========================================

    private CreditUsageDto makeResponse(
            CreditHistory usage,
            String requestKey,
            String status,
            int remainingCredits) {

        return CreditUsageDto.builder()

                .memberId(
                        usage.getCreditBalance()
                                .getMember()
                                .getMemberId())

                .creditBalanceId(
                        usage.getCreditBalance()
                                .getCreditBalanceId())

                .featureCode(
                        usage.getAiFn()
                                .getFeatureCode())

                .requestKey(requestKey)

                .usedCredits(
                        Math.negateExact(
                                usage.getAmount()))

                .remainingCredits(
                        remainingCredits)

                .status(status)

                .build();
    }
    
	 // ========================================
	 // 12. 기존 트랜잭션 참여용 크레딧 선차감
	 // ========================================
	 @Override
	 @Transactional(propagation = Propagation.MANDATORY)
	 public CreditUsageDto reserveInTransaction(
	         Long memberId,
	         String featureCode,
	         int quantity,
	         String requestKey) {
	
	     return reserve(
	             memberId,
	             featureCode,
	             quantity,
	             requestKey);
	 }
	
	
	 // ========================================
	 // 13. 기존 트랜잭션 참여용 차감 확정
	 // ========================================
	 @Override
	 @Transactional(propagation = Propagation.MANDATORY)
	 public CreditUsageDto completeInTransaction(
	         Long memberId,
	         String requestKey) {
	
	     return complete(
	             memberId,
	             requestKey);
	 }
	
	
	 // ========================================
	 // 14. 기존 트랜잭션 참여용 크레딧 복구
	 // ========================================
	 @Override
	 @Transactional(propagation = Propagation.MANDATORY)
	 public CreditUsageDto refundInTransaction(
	         Long memberId,
	         String requestKey) {
	
	     return refund(
	             memberId,
	             requestKey);
	 }
}
