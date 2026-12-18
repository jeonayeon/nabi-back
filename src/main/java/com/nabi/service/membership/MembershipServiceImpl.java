package com.nabi.service.membership;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.dto.MembershipDto;
import com.nabi.dto.membership.MembershipCurrentDto;
import com.nabi.entity.CreditBalance;
import com.nabi.entity.FeaturePolicy;
import com.nabi.entity.Membership;
import com.nabi.entity.MembershipUser;
import com.nabi.repository.FeaturePolicyRepository;
import com.nabi.repository.MemberRepository;
import com.nabi.repository.MembershipRepository;
import com.nabi.repository.MembershipUserRepository;
import com.nabi.service.credit.CreditService;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.nabi.repository.SubmissionFileRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MembershipServiceImpl implements MembershipService {

    private final MemberRepository memberRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipUserRepository membershipUserRepository;
    private final FeaturePolicyRepository featurePolicyRepository;
    private final CreditService creditService;
    private final SubmissionFileRepository submissionFileRepository;

    private static final String FREE = "FREE";
    private static final String PREMIUM = "PREMIUM";

    private static final ZoneId KST =
            ZoneId.of("Asia/Seoul");

    // ========================================
    // 1. 이용 가능한 요금제 목록 조회
    // ========================================

    @Override
    public List<MembershipDto> getMembershipPlans() {

        return membershipRepository
                .findByIsUseTrueOrderByDurationMonthsAscMembershipIdAsc()
                .stream()
                .map(Membership::toDto)
                .collect(Collectors.toList());
    }

    // ========================================
    // 2. 현재 이용권 조회
    // ========================================

    @Override
    @Transactional
    public MembershipCurrentDto getCurrentMembership(Long memberId) {

    	LocalDateTime now = LocalDateTime.now(KST);

    	// 크레딧 최초 지급 및 월별 갱신
    	CreditBalance credit = creditService.ensureCurrentCredit(memberId, now);

        // 현재 유효한 프리미엄 이용권 확인
        MembershipUser activeMembership =
                findActivePremiumMembership(memberId, now);

        boolean premium = activeMembership != null;

        // 현재 적용할 요금제
        Membership membership;

        if (premium) {
            membership = activeMembership.getMembership();
        } else {
            membership = membershipRepository
                    .findByTypeAndDurationMonthsAndIsUseTrue(FREE, 1)
                    .orElseThrow(() -> new IllegalStateException(
                            "무료 요금제가 등록되지 않았습니다."));
        }

        // ========================================
        // 크레딧 잔액 조회
        // ========================================

        int monthlyCredits = credit.getGranted();

        Integer remainingCredits = credit.getBalance();

        Integer usedCredits =
                credit.getGranted() - credit.getBalance();

        // ========================================
        // 구독 해지 및 변경 예정 이용권
        // ========================================

        boolean cancelScheduled =
                premium && activeMembership.getCancelAt() != null;

        Membership nextMembership =
                premium ? activeMembership.getNextMembership() : null;

        String status;

        if (!premium) {
            status = "FREE";
        } else if (cancelScheduled) {
            status = "CANCEL_SCHEDULED";
        } else {
            status = "ACTIVE";
        }
        
        // 월 업로드 허용량
        Integer monthlyUploadLimit =
                getPolicyLimit("UPLOAD_MONTHLY", premium);

        // 현재 사용 기간의 전체 업로드 페이지 수
        Long uploadPageSum =
                submissionFileRepository.sumUploadPages(
                        memberId,
                        credit.getPeriodStart(),
                        credit.getPeriodEnd());

        // 페이지 수 미확인 파일 개수
        long unknownUploadFileCount =
                submissionFileRepository
                .countByMember_MemberIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThanAndPageCountIsNull(
                        memberId,
                        credit.getPeriodStart(),
                        credit.getPeriodEnd());

        // 정확한 사용량 집계 가능 여부
        boolean uploadUsageComplete =
                unknownUploadFileCount == 0;

        // 사용한 페이지 수
        Integer usedUploadPages = uploadUsageComplete
                ? Math.toIntExact(uploadPageSum)
                : null;

        // 남은 페이지 수
        Integer remainingUploadPages =
                uploadUsageComplete && monthlyUploadLimit != null
                ? Math.max(0, monthlyUploadLimit - usedUploadPages)
                : null;

        // ========================================
        // 응답 DTO 구성
        // ========================================

        return MembershipCurrentDto.builder()

                .membershipUserId(premium
                        ? activeMembership.getMembershipUserId()
                        : null)

                .membershipId(membership.getMembershipId())
                .type(membership.getType())
                .membershipName(premium ? "프리미엄" : "무료")
                .durationMonths(membership.getDurationMonths())
                .price(membership.getPrice())
                .status(status)

                .startAt(premium
                        ? activeMembership.getStartAt() : null)

                .endAt(premium
                        ? activeMembership.getEndAt() : null)

                .nextPayAt(premium
                        && !cancelScheduled
                        && Boolean.TRUE.equals(activeMembership.getAutoPayment())
                        ? activeMembership.getNextPayAt() : null)

                .autoPayment(premium
                        && !cancelScheduled
                        && Boolean.TRUE.equals(activeMembership.getAutoPayment()))

                .cancelScheduled(cancelScheduled)

                .cancelAt(premium
                        ? activeMembership.getCancelAt() : null)

                .nextMembershipId(nextMembership == null
                        ? null : nextMembership.getMembershipId())

                .nextDurationMonths(nextMembership == null
                        ? null : nextMembership.getDurationMonths())

                .nextPrice(nextMembership == null
                        ? null : nextMembership.getPrice())

                // 크레딧 정보
                .creditInitialized(credit != null)
                .monthlyCredits(monthlyCredits)
                .usedCredits(usedCredits)
                .remainingCredits(remainingCredits)

                .creditPeriodStart(credit == null
                        ? null : credit.getPeriodStart())

                .creditPeriodEnd(credit == null
                        ? null : credit.getPeriodEnd())

                .monthlyUploadLimit(monthlyUploadLimit)
                .usedUploadPages(usedUploadPages)
                .remainingUploadPages(remainingUploadPages)
                .unknownUploadFileCount(unknownUploadFileCount)
                .uploadUsageComplete(uploadUsageComplete)

                .imageUploadLimit(
                        getPolicyLimit("UPLOAD_IMAGE_COUNT", premium))

                .pdfPageLimit(
                        getPolicyLimit("UPLOAD_PDF_PAGES", premium))

                .imageSizeLimit(
                        getPolicyLimit("UPLOAD_IMAGE_SIZE", premium))

                .gradingQuestionLimit(
                        getPolicyLimit("GRADING_QUESTION_COUNT", premium))

                .retryLimit(
                        getPolicyLimit("GRADING_RETRY_COUNT", premium))

                .build();
    }

    // ========================================
    // 3. 유효한 프리미엄 이용권 조회
    // ========================================

    private MembershipUser findActivePremiumMembership(
            Long memberId,
            LocalDateTime now) {

        List<MembershipUser> memberships =
                membershipUserRepository
                .findByMember_MemberIdOrderByMembershipUserIdDesc(memberId);

        return memberships.stream()

                .filter(item -> item.getMembership() != null)

                .filter(item -> PREMIUM.equals(
                        item.getMembership().getType()))

                .filter(item -> "SUCCESS".equals(item.getStatus()))

                .filter(item -> item.getStartAt() != null
                        && !item.getStartAt().isAfter(now))

                .filter(item -> item.getEndAt() != null
                        && item.getEndAt().isAfter(now))

                .findFirst()
                .orElse(null);
    }

    // ========================================
    // 4. 회원 등급별 정책 조회
    // ========================================

    private Integer getPolicyLimit(
            String featureCode,
            boolean premium) {

        FeaturePolicy policy = featurePolicyRepository
                .findById(featureCode)
                .orElseThrow(() -> new IllegalStateException(
                        "등록되지 않은 정책입니다: " + featureCode));

        return premium
                ? policy.getPremiumLimit()
                : policy.getFreeLimit();
    }

    // ========================================
    // 5. 이용 기간 변경 예약
    // ========================================

    @Override
    @Transactional
    public void changeMembershipPeriod(
         Long memberId,
         Long nextMembershipId) {

        // 동일 회원의 동시 변경 요청 방지
        memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() -> new ResponseStatusException(
                         HttpStatus.NOT_FOUND,
                        "존재하지 않는 회원입니다."));

        LocalDateTime now = LocalDateTime.now(KST);
 
        MembershipUser current =
             findActivePremiumMembership(memberId, now);

        // 무료 회원은 이용 기간 변경 불가
        if (current == null) {
            throw new ResponseStatusException(
                 HttpStatus.CONFLICT,
                 "이용 중인 프리미엄 이용권이 없습니다.");
        }

        // 해지 예정이거나 자동 결제가 없는 경우 변경 불가
        if (current.getCancelAt() != null
             || !Boolean.TRUE.equals(current.getAutoPayment())
             || current.getNextPayAt() == null
             || !current.getNextPayAt().isAfter(now)) {

            throw new ResponseStatusException(
                 HttpStatus.CONFLICT,
                 "다음 결제가 예정된 이용권만 변경할 수 있습니다.");
        }

        // 변경할 이용권 조회
        Membership next = membershipRepository
             .findById(nextMembershipId)
             .orElseThrow(() -> new ResponseStatusException(
                     HttpStatus.NOT_FOUND,
                     "존재하지 않는 이용권입니다."));

        // 사용 가능한 프리미엄 이용권만 선택 가능
        if (!PREMIUM.equals(next.getType())
             || !Boolean.TRUE.equals(next.getIsUse())) {

            throw new ResponseStatusException(
                 HttpStatus.BAD_REQUEST,
                 "변경할 수 없는 이용권입니다.");
        }

        // 현재 이용권과 동일한 경우 변경 예약 취소
        if (current.getMembership().getMembershipId()
             .equals(nextMembershipId)) {

            current.setNextMembership(null);

        } else {

            // 다음 결제일부터 적용할 이용권 등록
            current.setNextMembership(next);
        }

        membershipUserRepository.save(current);
    } 
    
	 // ========================================
	 // 6. 구독 해지 예약
	 // ========================================
	
	 @Override
	 @Transactional
	 public void cancelMembership(Long memberId) {
	
	     // 동일 회원의 동시 요청 방지
	     memberRepository.findByIdForUpdate(memberId)
	             .orElseThrow(() -> new ResponseStatusException(
	                     HttpStatus.NOT_FOUND,
	                     "존재하지 않는 회원입니다."));
	
	     LocalDateTime now = LocalDateTime.now(KST);
	
	     MembershipUser current =
	             findActivePremiumMembership(memberId, now);
	
	     // 무료 회원은 구독 해지 불가
	     if (current == null) {
	         throw new ResponseStatusException(
	                 HttpStatus.CONFLICT,
	                 "해지할 프리미엄 이용권이 없습니다.");
	     }
	
	     // 이미 해지 신청한 경우 중복 처리 방지
	     if (current.getCancelAt() != null) {
	         return;
	     }
	
	     // 다음 자동 결제 중단
	     current.setAutoPayment(false);
	
	     // 포인트 자동 결제 비활성화
	     current.setAutoPoint(false);
	
	     // 해지 신청일 저장
	     current.setCancelAt(now);
	
	     // 이용 기간 변경 예약 취소
	     current.setNextMembership(null);
	
	     // 다음 결제 예정일 제거
	     current.setNextPayAt(null);
	
	     // 현재 이용 기간 및 상태는 유지
	     membershipUserRepository.save(current);
	 }
}