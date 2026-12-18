package com.nabi.service.credit;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.credit.ProblemCreditPolicyDto;
import com.nabi.entity.CreditBalance;
import com.nabi.entity.FeaturePolicy;
import com.nabi.repository.FeaturePolicyRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ProblemCreditQueryService {

    private final CreditService creditService;

    private final FeaturePolicyRepository
            featurePolicyRepository;

    private static final ZoneId KST =
            ZoneId.of("Asia/Seoul");


    // ========================================
    // 1. 문제풀이 크레딧 정책 조회
    // ========================================

    @Transactional
    public ProblemCreditPolicyDto getCreditPolicy(
            Long memberId) {

        // 회원 인증 여부 확인
        if (memberId == null || memberId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 인증이 필요합니다."
            );
        }


        // 현재 시간
        LocalDateTime now =
                LocalDateTime.now(KST)
                    .truncatedTo(ChronoUnit.MICROS);


        // 현재 크레딧 조회 및 필요 시 지급
        CreditBalance credit =
                creditService.ensureCurrentCredit(
                        memberId,
                        now
                );


        // 인식 기본 비용
        int recognitionBase =
                getCreditCost(
                        "AI_RECOGNITION_BASE",
                        "REQUEST"
                );


        // 인식 문항당 비용
        int recognitionQuestion =
                getCreditCost(
                        "AI_RECOGNITION_QUESTION",
                        "QUESTION"
                );


        // 채점 기본 비용
        int gradingBase =
                getCreditCost(
                        "AI_GRADING_BASE",
                        "REQUEST"
                );


        // 채점 문항당 비용
        int gradingQuestion =
                getCreditCost(
                        "AI_GRADING_QUESTION",
                        "QUESTION"
                );


        // 응답 DTO 반환
        return ProblemCreditPolicyDto.builder()

                .remainingCredits(
                        credit.getBalance()
                )

                .recognitionBaseCredits(
                        recognitionBase
                )

                .recognitionQuestionCredits(
                        recognitionQuestion
                )

                .gradingBaseCredits(
                        gradingBase
                )

                .gradingQuestionCredits(
                        gradingQuestion
                )

                .build();
    }


    // ========================================
    // 2. 기능별 크레딧 비용 조회
    // ========================================

    private int getCreditCost(
            String featureCode,
            String expectedUnit) {

        FeaturePolicy policy =
                featurePolicyRepository
                    .findById(featureCode)
                    .orElseThrow(() ->
                        new ResponseStatusException(
                            HttpStatus.INTERNAL_SERVER_ERROR,
                            "크레딧 정책이 등록되지 않았습니다."
                        )
                    );


        // 비용 및 차감 단위 검증
        if (policy.getCreditCost() == null
                || policy.getCreditCost() < 0
                || !expectedUnit.equals(policy.getUnit())) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "크레딧 정책이 올바르지 않습니다."
            );
        }

        return policy.getCreditCost();
    }
}