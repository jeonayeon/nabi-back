package com.nabi.service.aiLog;

import java.util.Map;

public interface AiLogService {

    // 기존 AI 호출 및 사용량 저장
    Map<String, Object> post(
        Long memberId,
        String featureCode,
        String url,
        Object body
    ) throws Exception;


    // 이미 호출한 AI의 사용량을 직접 저장
    void recordUsage(
        Long memberId,
        String featureCode,
        String requestId,
        String model,
        Long inputTokens,
        Long outputTokens,
        Double elapsedSeconds
    );
}