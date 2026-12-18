package com.nabi.service.aiLog;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import com.nabi.entity.AiCallLog;
import com.nabi.entity.FeaturePolicy;
import com.nabi.entity.Member;
import com.nabi.repository.AiCallLogRepository;
import com.nabi.repository.FeaturePolicyRepository;

@Service
public class AiLogServiceImpl implements AiLogService {

    /**
     * LLM 호출 기록 (ai_call_log)
     * - 파이썬이 응답 헤더(X-AI-Model · Input · Output · Cost · Ms)로
     *   사용량을 보내 주면 꺼내서 저장
     * - 헤더 없는 성공(LLM 안 쓴 요청)은 기록 안 함
     */

    @Autowired
    private AiCallLogRepository aiCallLogRepository;

    @Autowired
    private FeaturePolicyRepository featurePolicyRepository;

    // 달러 → 원 환율
    private static final BigDecimal KRW_RATE = new BigDecimal("1450");

    // ========================================
    // 기존 AI 호출 및 사용량 저장
    // ========================================

    // REQUIRES_NEW: 호출한 쪽과 별도의 트랜잭션 사용
    // noRollbackFor: 파이썬 호출 실패 시 저장한 ERROR 기록 유지
    @Override
    @Transactional(
        propagation = Propagation.REQUIRES_NEW,
        noRollbackFor = Exception.class
    )
    public Map<String, Object> post(
            Long memberId,
            String featureCode,
            String url,
            Object body
    ) throws Exception {

        long start = System.currentTimeMillis();

        try {

            ResponseEntity<Map> res =
                    new RestTemplate().postForEntity(url, body, Map.class);

            Map<String, Object> result = res.getBody();

            // 파이썬이 {"error": "..."}로 실패를 반환한 경우
            String pyError =
                    (result != null && result.get("error") != null)
                            ? String.valueOf(result.get("error"))
                            : null;

            save(
                memberId,
                featureCode,
                res.getHeaders(),
                start,
                pyError == null ? "SUCCESS" : "ERROR",
                pyError == null ? null : "PY_ERROR",
                pyError
            );

            return result;

        } catch (HttpStatusCodeException e) {

            // 파이썬 HTTP 4xx, 5xx 오류
            save(
                memberId,
                featureCode,
                e.getResponseHeaders(),
                start,
                "ERROR",
                "HTTP_" + e.getRawStatusCode(),
                e.getResponseBodyAsString()
            );

            throw e;

        } catch (Exception e) {

            save(
                memberId,
                featureCode,
                null,
                start,
                "ERROR",
                e.getClass().getSimpleName(),
                e.getMessage()
            );

            throw e;
        }
    }

    // ========================================
    // AI 호출 기록 저장 (헤더 기반)
    // ========================================

    private void save(
            Long memberId,
            String featureCode,
            HttpHeaders h,
            long start,
            String status,
            String errorType,
            String errorMessage
    ) {

        String model =
                h == null ? null : h.getFirst("X-AI-Model");

        // LLM을 사용하지 않은 성공 요청은 기록하지 않음
        if (model == null && "SUCCESS".equals(status)) {
            return;
        }

        // feature_policy에 기능 코드가 없으면 기록 건너뜀
        if (!featurePolicyRepository.existsById(featureCode)) {

            System.out.println(
                "[AI 기록 건너뜀] feature_policy에 없는 코드 - "
                + featureCode
            );

            return;
        }

        try {

            AiCallLog log = AiCallLog.builder()

                .member(
                    memberId == null
                        ? null
                        : Member.builder()
                            .memberId(memberId)
                            .build()
                )

                .aiFn(
                    FeaturePolicy.builder()
                        .featureCode(featureCode)
                        .build()
                )

                .requestId(UUID.randomUUID().toString())

                .provider("ANTHROPIC")

                .modelName(model == null ? "unknown" : model)

                .inputTokens(toInt(h, "X-AI-Input"))

                .outputTokens(toInt(h, "X-AI-Output"))

                .cost(
                    h == null || h.getFirst("X-AI-Cost") == null
                        ? null
                        : new BigDecimal(h.getFirst("X-AI-Cost"))
                            .multiply(KRW_RATE)
                )

                .currency("KRW")

                .status(status)

                .durationMs(
                    (int) (System.currentTimeMillis() - start)
                )

                .finishedAt(LocalDateTime.now())

                .errorType(errorType)

                .errorMessage(
                    errorMessage == null
                        ? null
                        : (
                            errorMessage.length() > 2000
                                ? errorMessage.substring(0, 2000)
                                : errorMessage
                        )
                )

                .build();

            aiCallLogRepository.save(log);

        } catch (Exception e) {

            e.printStackTrace();

            System.out.println(
                "[AI 기록 실패] "
                + featureCode
                + " - "
                + e.getMessage()
            );
        }
    }

    // ========================================
    // 헤더 숫자 Integer 변환
    // ========================================

    private Integer toInt(HttpHeaders h, String name) {

        if (h == null || h.getFirst(name) == null) {
            return null;
        }

        return Integer.valueOf(h.getFirst(name));
    }

    // ========================================
    // AI 응답 Body 기반 사용량 직접 저장
    // ========================================

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordUsage(
            Long memberId,
            String featureCode,
            String requestId,
            String model,
            Long inputTokens,
            Long outputTokens,
            Double elapsedSeconds
    ) {

        AiCallLog usageLog = AiCallLog.builder()

            // 사용자 정보
            .member(
                memberId == null
                    ? null
                    : Member.builder()
                        .memberId(memberId)
                        .build()
            )

            // AI 기능 코드
            .aiFn(
                FeaturePolicy.builder()
                    .featureCode(featureCode)
                    .build()
            )

            // AI 호출 식별자
            .requestId(requestId)

            // AI 제공 업체
            .provider("ANTHROPIC")

            // 사용 모델
            .modelName(model)

            // 입력 토큰
            .inputTokens(
                inputTokens == null
                    ? null
                    : Math.toIntExact(inputTokens)
            )

            // 출력 토큰
            .outputTokens(
                outputTokens == null
                    ? null
                    : Math.toIntExact(outputTokens)
            )

            // AI 토큰 사용량 기반 예상 비용 계산
            .cost(
                calculateCost(
                    model,
                    inputTokens,
                    outputTokens
                )
            )

            .currency("KRW")

            // AI 응답 성공 상태
            .status("SUCCESS")

            // 초 단위를 밀리초로 변환
            .durationMs(
                elapsedSeconds == null
                    ? null
                    : Math.toIntExact(
                        Math.round(elapsedSeconds * 1000)
                    )
            )

            .finishedAt(LocalDateTime.now())

            .build();

        aiCallLogRepository.save(usageLog);
    }

    // ========================================
    // AI 모델별 토큰 비용 계산 (KRW)
    // ========================================

    private BigDecimal calculateCost(
            String model,
            Long inputTokens,
            Long outputTokens
    ) {

        if (model == null
                || inputTokens == null
                || outputTokens == null
                || inputTokens < 0
                || outputTokens < 0) {

            return null;
        }

        BigDecimal inputPrice;
        BigDecimal outputPrice;

        switch (model) {

            case "claude-sonnet-5-5":

                inputPrice = new BigDecimal("2.00");
                outputPrice = new BigDecimal("10.00");
                break;

            default:
                return null;
        }

        BigDecimal inputCost =
                BigDecimal.valueOf(inputTokens)
                    .multiply(inputPrice)
                    .movePointLeft(6);

        BigDecimal outputCost =
                BigDecimal.valueOf(outputTokens)
                    .multiply(outputPrice)
                    .movePointLeft(6);

        return inputCost
                .add(outputCost)
                .multiply(KRW_RATE)
                .setScale(8, RoundingMode.HALF_UP);
    }

}