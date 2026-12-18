package com.nabi.service.leveltest;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.leveltest.LevelTestAnalysisCreditDto;

import com.nabi.entity.FeaturePolicy;
import com.nabi.entity.LevelTestSession;

import com.nabi.repository.FeaturePolicyRepository;
import com.nabi.repository.LevelTestSessionRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LevelTestAnalysisCreditQueryServiceImpl
        implements LevelTestAnalysisCreditQueryService {

    private final LevelTestSessionRepository sessionRepository;

    private final FeaturePolicyRepository featurePolicyRepository;

    private static final String FEATURE_CODE =
            "AI_LEVEL_TEST_ANALYSIS";


    // ========================================
    // 레벨테스트 AI 분석 예상 크레딧 조회
    // ========================================
    @Override
    public LevelTestAnalysisCreditDto getAnalysisCredit(
            Long memberId,
            Long sessionId
    ) {

        // 1. 회원 정보 검증
        if (memberId == null || memberId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 인증이 필요합니다."
            );
        }


        // 2. 기존 AI 분석 완료 이력 확인
        boolean hasCompletedAnalysis =
                sessionRepository
                    .existsByMember_MemberIdAndStatusAndCompletedAtIsNotNull(
                            memberId,
                            "COMPLETED"
                    );


        // 3. 최초 무료 분석 여부
        boolean firstAnalysisFree =
                !hasCompletedAnalysis;


        // 4. 회원의 AI 분석 진행 여부
        boolean analysisInProgress =
                sessionRepository
                    .existsByMember_MemberIdAndStatus(
                            memberId,
                            "ANALYZING"
                    );


        // 5. 대상 시험의 분석 완료 여부
        boolean analysisCompleted = false;

        if (sessionId != null) {

            LevelTestSession session =
                    sessionRepository
                        .findBySessionIdAndMember_MemberId(
                                sessionId,
                                memberId
                        )
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "레벨테스트 정보를 찾을 수 없습니다."
                                )
                        );

            analysisCompleted =
                    "COMPLETED".equals(
                            session.getStatus()
                    );
        }


        // 6. AI 분석 크레딧 정책 조회
        FeaturePolicy policy =
                featurePolicyRepository
                    .findById(FEATURE_CODE)
                    .orElseThrow(() ->
                            new ResponseStatusException(
                                    HttpStatus.INTERNAL_SERVER_ERROR,
                                    "레벨테스트 AI 분석 정책이 없습니다."
                            )
                    );


        // 7. 차감 정책 검증
        Integer paidAnalysisCredits =
                policy.getCreditCost();

        if (paidAnalysisCredits == null
                || paidAnalysisCredits < 0) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "AI 분석 크레딧 정책이 올바르지 않습니다."
            );
        }


        // 8. 예상 필요 크레딧 계산
        int requiredCredits;

        String message;

        if (analysisCompleted) {

            requiredCredits = 0;

            message =
                    "이미 완료된 AI 분석 결과는 "
                    + "무료로 조회할 수 있습니다.";

        } else if (firstAnalysisFree) {

            requiredCredits = 0;

            message =
                    "최초 AI 종합 학습 분석은 "
                    + "무료로 제공됩니다.";

        } else {

            requiredCredits = paidAnalysisCredits;

            message =
                    "AI 종합 학습 분석에 "
                    + paidAnalysisCredits
                    + "C가 사용됩니다.";
        }


        // 9. 조회 결과 반환
        return LevelTestAnalysisCreditDto.builder()

                .success(true)

                .firstAnalysisFree(firstAnalysisFree)

                .paidAnalysisCredits(paidAnalysisCredits)

                .requiredCredits(requiredCredits)

                .analysisCompleted(analysisCompleted)

                .analysisInProgress(analysisInProgress)

                .message(message)

                .build();
    }
}