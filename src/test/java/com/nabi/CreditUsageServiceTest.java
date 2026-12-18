
package com.nabi;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.credit.CreditUsageDto;
import com.nabi.repository.CreditHistoryRepository;
import com.nabi.service.credit.CreditService;
import com.nabi.service.credit.CreditUsageService;

@SpringBootTest
class CreditUsageServiceTest {

    @Autowired
    private CreditService creditService;

    @Autowired
    private CreditUsageService creditUsageService;

    @Autowired
    private CreditHistoryRepository creditHistoryRepository;

    private static final Long MEMBER_ID = 7L;

    private static final String FEATURE_CODE =
            "AI_GRADING_MATH";

    private static final ZoneId KST =
            ZoneId.of("Asia/Seoul");

    // ========================================
    // 1. 크레딧 차감 및 복구 테스트
    // ========================================

    @Test
    void reserveAndRefundTest() {

        String requestKey =
                "TEST:" + UUID.randomUUID();

        String useKey =
                "USE:" + MEMBER_ID + ":" + requestKey;

        String refundKey =
                "REFUND:" + MEMBER_ID + ":" + requestKey;

        System.out.println(
                "테스트 요청 키: " + requestKey);

        // 테스트 시작 전 실제 잔액 조회
        int beforeBalance = getBalance();

        assertTrue(
                beforeBalance >= 25,
                "테스트에 필요한 크레딧이 부족합니다.");

        System.out.println(
                "1. 최초 잔액: " + beforeBalance + "C");

        boolean reserved = false;

        try {

            // ========================================
            // 2. 수학 5문제 크레딧 선차감
            // ========================================

            CreditUsageDto reserve =
                    creditUsageService.reserve(
                            MEMBER_ID,
                            FEATURE_CODE,
                            5,
                            requestKey);

            reserved = true;

            assertEquals(
                    "RESERVED",
                    reserve.getStatus());

            assertEquals(
                    25,
                    reserve.getUsedCredits().intValue());

            assertEquals(
                    beforeBalance - 25,
                    getBalance());

            System.out.println(
                    "2. 선차감 후 잔액: "
                    + getBalance() + "C");

            // ========================================
            // 3. 동일 요청 중복 차감 방지
            // ========================================

            ResponseStatusException duplicate =
                    assertThrows(
                            ResponseStatusException.class,
                            () -> creditUsageService.reserve(
                                    MEMBER_ID,
                                    FEATURE_CODE,
                                    5,
                                    requestKey));

            assertEquals(
                    HttpStatus.CONFLICT,
                    duplicate.getStatus());

            assertEquals(
                    beforeBalance - 25,
                    getBalance());

            System.out.println(
                    "3. 중복 차감 차단 성공");

            // ========================================
            // 4. AI 처리 실패 가정 및 크레딧 복구
            // ========================================

            CreditUsageDto refund =
                    creditUsageService.refund(
                            MEMBER_ID,
                            requestKey);

            assertEquals(
                    "REFUNDED",
                    refund.getStatus());

            assertEquals(
                    beforeBalance,
                    getBalance());

            System.out.println(
                    "4. 복구 후 잔액: "
                    + getBalance() + "C");

            // ========================================
            // 5. 중복 복구 방지
            // ========================================

            creditUsageService.refund(
                    MEMBER_ID,
                    requestKey);

            assertEquals(
                    beforeBalance,
                    getBalance());

            System.out.println(
                    "5. 중복 복구 방지 성공");

            // ========================================
            // 6. 복구된 요청 완료 처리 차단
            // ========================================

            ResponseStatusException invalidComplete =
                    assertThrows(
                            ResponseStatusException.class,
                            () -> creditUsageService.complete(
                                    MEMBER_ID,
                                    requestKey));

            assertEquals(
                    HttpStatus.CONFLICT,
                    invalidComplete.getStatus());

            System.out.println(
                    "6. 복구된 요청 완료 처리 차단 성공");

            // ========================================
            // 7. 차감 및 복구 이력 확인
            // ========================================

            assertTrue(
                    creditHistoryRepository
                            .existsByEventKey(useKey));

            assertTrue(
                    creditHistoryRepository
                            .existsByEventKey(refundKey));

            System.out.println(
                    "7. 차감 및 복구 이력 저장 성공");

            // ========================================
            // 8. 크레딧 잔액 부족 테스트
            // ========================================

            int excessiveQuantity =
                    getBalance() / 5 + 1;

            String excessiveRequestKey =
                    "TEST:" + UUID.randomUUID();

            ResponseStatusException insufficient =
                    assertThrows(
                            ResponseStatusException.class,
                            () -> creditUsageService.reserve(
                                    MEMBER_ID,
                                    FEATURE_CODE,
                                    excessiveQuantity,
                                    excessiveRequestKey));

            assertEquals(
                    HttpStatus.CONFLICT,
                    insufficient.getStatus());

            assertEquals(
                    beforeBalance,
                    getBalance());

            assertFalse(
                    creditHistoryRepository.existsByEventKey(
                            "USE:" + MEMBER_ID + ":"
                            + excessiveRequestKey));

            System.out.println(
                    "8. 크레딧 부족 차단 성공");

            System.out.println(
                    "================================");

            System.out.println(
                    "크레딧 차감 및 복구 테스트 성공");

        } finally {

            // 테스트 도중 실패하더라도
            // 선차감된 크레딧은 복구 시도
            if (reserved) {

                creditUsageService.refund(
                        MEMBER_ID,
                        requestKey);
            }

            System.out.println(
                    "최종 크레딧 잔액: "
                    + getBalance() + "C");
        }
    }

    // ========================================
    // 현재 크레딧 잔액 조회
    // ========================================

    private int getBalance() {

        return creditService.ensureCurrentCredit(
                MEMBER_ID,
                LocalDateTime.now(KST)
        ).getBalance();
    }
    
 // ========================================
 // 정상 완료 및 완료 후 복구 방지 테스트
 // ========================================

 @Test
 void reserveAndCompleteTest() {

     String requestKey =
             "TEST:COMPLETE:" + UUID.randomUUID();

     int beforeBalance = getBalance();

     // 1. 크레딧 선차감 요청
     CreditUsageDto reserve =
             creditUsageService.reserve(
                     MEMBER_ID,
                     "AI_RECOGNITION",
                     1,
                     requestKey);

     assertEquals(
             "RESERVED",
             reserve.getStatus());

     assertEquals(
             0,
             reserve.getUsedCredits().intValue());

     System.out.println("1. AI 요청 예약 성공");

     // 2. 정상 완료 처리
     CreditUsageDto complete =
             creditUsageService.complete(
                     MEMBER_ID,
                     requestKey);

     assertEquals(
             "COMPLETED",
             complete.getStatus());

     System.out.println("2. 정상 완료 처리 성공");

     // 3. 중복 완료 방지
     CreditUsageDto duplicate =
             creditUsageService.complete(
                     MEMBER_ID,
                     requestKey);

     assertEquals(
             "COMPLETED",
             duplicate.getStatus());

     System.out.println("3. 중복 완료 처리 방지 성공");

     // 4. 완료된 요청 복구 차단
     ResponseStatusException invalidRefund =
             assertThrows(
                     ResponseStatusException.class,
                     () -> creditUsageService.refund(
                             MEMBER_ID,
                             requestKey));

     assertEquals(
             HttpStatus.CONFLICT,
             invalidRefund.getStatus());

     System.out.println("4. 완료된 요청 복구 차단 성공");

     // 5. 완료 이력 저장 확인
     assertTrue(
             creditHistoryRepository.existsByEventKey(
                     "COMPLETE:" + MEMBER_ID
                     + ":" + requestKey));

     assertFalse(
             creditHistoryRepository.existsByEventKey(
                     "REFUND:" + MEMBER_ID
                     + ":" + requestKey));

     // 6. 기존 크레딧 잔액 유지 확인
     assertEquals(
             beforeBalance,
             getBalance());

     System.out.println("5. 완료 이력 저장 성공");

     System.out.println(
             "최종 크레딧 잔액: "
             + getBalance() + "C");

     System.out.println(
             "크레딧 정상 완료 테스트 성공");
 }
}
