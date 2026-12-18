package com.nabi.service.point;

import org.springframework.data.domain.Page;

import com.nabi.dto.point.PointSummaryDto;
import com.nabi.dto.point.PointHistoryResponseDto;

public interface PointService {

    // 포인트 요약 정보 조회
    PointSummaryDto getSummary(Long memberId);

    // 포인트 이력 조회
    Page<PointHistoryResponseDto> getHistory(
            Long memberId,
            String type,
            int page,
            int size);

    // 포인트 적립
    PointHistoryResponseDto earnPoints(
            Long memberId,
            long amount,
            String content,
            String refType,
            Long refId,
            String eventKey);

    // 포인트 사용
    PointHistoryResponseDto usePoints(
            Long memberId,
            long amount,
            String content,
            String refType,
            Long refId,
            String eventKey);
}