
package com.nabi.service.point;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.point.PointSummaryDto;
import com.nabi.dto.point.PointHistoryResponseDto;

import com.nabi.entity.Member;
import com.nabi.entity.PointHistory;

import com.nabi.repository.MemberRepository;
import com.nabi.repository.PointHistoryRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PointServiceImpl implements PointService {

    private final MemberRepository memberRepository;

    private final PointHistoryRepository
            pointHistoryRepository;

    private static final ZoneId KST =
            ZoneId.of("Asia/Seoul");

    private static final String EARN = "EARN";

    private static final String USE = "USE";

    // ========================================
    // 1. 포인트 요약 조회
    // ========================================

    @Override
    public PointSummaryDto getSummary(Long memberId) {

        Member member = memberRepository
                .findById(memberId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "회원 정보를 찾을 수 없습니다."));

        LocalDateTime now =
                LocalDateTime.now(KST);

        // 이번 달 시작일
        LocalDateTime monthStart =
                now.toLocalDate()
                        .withDayOfMonth(1)
                        .atStartOfDay();

        // 다음 달 시작일
        LocalDateTime monthEnd =
                monthStart.plusMonths(1);

        Long totalEarned =
                pointHistoryRepository
                        .sumEarnedPoints(memberId);

        Long totalUsed =
                pointHistoryRepository
                        .sumUsedPoints(memberId);

        Long monthlyEarned =
                pointHistoryRepository
                        .sumMonthlyEarnedPoints(
                                memberId,
                                monthStart,
                                monthEnd);

        Long monthlyUsed =
                pointHistoryRepository
                        .sumMonthlyUsedPoints(
                                memberId,
                                monthStart,
                                monthEnd);

        return PointSummaryDto.builder()

                .currentPoints(member.getPoint())

                .totalEarnedPoints(totalEarned)

                // 사용량은 화면에서 양수로 표시
                .totalUsedPoints(Math.abs(totalUsed))

                .monthlyEarnedPoints(monthlyEarned)

                .monthlyUsedPoints(Math.abs(monthlyUsed))

                .build();
    }

    // ========================================
    // 2. 포인트 이력 조회
    // ========================================

    @Override
    public Page<PointHistoryResponseDto> getHistory(
            Long memberId,
            String type,
            int page,
            int size) {

        if (page < 0 || size < 1 || size > 100) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "페이지 요청 정보가 올바르지 않습니다.");
        }

        String filter = type == null
                ? "ALL"
                : type.toUpperCase(Locale.ROOT);

        PageRequest pageable =
                PageRequest.of(page, size);

        Page<PointHistory> result;

        switch (filter) {

            case "ALL":

                result = pointHistoryRepository
                        .findByMember_MemberIdOrderByPointIdDesc(
                                memberId,
                                pageable);

                break;

            case EARN:
            case USE:

                result = pointHistoryRepository
                        .findByMember_MemberIdAndTypeOrderByPointIdDesc(
                                memberId,
                                filter,
                                pageable);

                break;

            default:

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "지원하지 않는 포인트 조회 유형입니다.");
        }

        return result.map(this::toResponseDto);
    }

    // ========================================
    // 3. 포인트 적립
    // ========================================

    @Override
    @Transactional
    public PointHistoryResponseDto earnPoints(
            Long memberId,
            long amount,
            String content,
            String refType,
            Long refId,
            String eventKey) {

        validateAmount(amount);

        return processPoints(
                memberId,
                EARN,
                amount,
                content,
                refType,
                refId,
                eventKey);
    }

    // ========================================
    // 4. 포인트 사용
    // ========================================

    @Override
    @Transactional
    public PointHistoryResponseDto usePoints(
            Long memberId,
            long amount,
            String content,
            String refType,
            Long refId,
            String eventKey) {

        validateAmount(amount);

        return processPoints(
                memberId,
                USE,
                -amount,
                content,
                refType,
                refId,
                eventKey);
    }

    // ========================================
    // 5. 공통 포인트 처리
    // ========================================

    private PointHistoryResponseDto processPoints(
            Long memberId,
            String type,
            long amount,
            String content,
            String refType,
            Long refId,
            String eventKey) {

        validateEvent(
                content,
                refType,
                eventKey);

        // 회원 단위 잠금
        Member member = memberRepository
                .findByIdForUpdate(memberId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "회원 정보를 찾을 수 없습니다."));

        if (!"ACTIVE".equals(member.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "포인트를 사용할 수 없는 회원입니다.");
        }

        // 중복 포인트 적립 및 사용 방지
        PointHistory existing =
                pointHistoryRepository
                        .findByEventKey(eventKey)
                        .orElse(null);

        if (existing != null) {

            boolean sameEvent =
                    Objects.equals(
                            existing.getMember().getMemberId(),
                            memberId)

                    && Objects.equals(
                            existing.getType(),
                            type)

                    && Objects.equals(
                            existing.getAmount(),
                            amount)

                    && Objects.equals(
                            existing.getContent(),
                            content)

                    && Objects.equals(
                            existing.getRefType(),
                            refType)

                    && Objects.equals(
                            existing.getRefId(),
                            refId);

            if (!sameEvent) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "이미 사용된 포인트 이벤트입니다.");
            }

            // 이미 처리된 동일 이벤트는 재처리하지 않음
            return toResponseDto(existing);
        }

        // 현재 보유 포인트
        long currentBalance = member.getPoint() == null
                ? 0L
                : member.getPoint();

        // 잔액 부족 확인
        if (amount < 0
                && currentBalance < -amount) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "보유 포인트가 부족합니다.");
        }

        long newBalance;

        try {

            newBalance = Math.addExact(
                    currentBalance,
                    amount);

        } catch (ArithmeticException e) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "처리할 수 없는 포인트 금액입니다.");
        }

        if (newBalance < 0) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "보유 포인트가 부족합니다.");
        }

        // 회원 포인트 잔액 변경
        member.setPoint(newBalance);

        // 포인트 변동 이력 생성
        PointHistory history =
                PointHistory.builder()

                        .member(member)

                        .type(type)

                        .amount(amount)

                        .balance(newBalance)

                        .content(content)

                        .refType(refType)

                        .refId(refId)

                        .eventKey(eventKey)

                        .build();

        // 회원 잔액과 이력은 동일 트랜잭션에서 저장
        history =
                pointHistoryRepository
                        .saveAndFlush(history);

        return toResponseDto(history);
    }

    // ========================================
    // 6. 금액 검증
    // ========================================

    private void validateAmount(long amount) {

        if (amount <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "포인트 금액은 0보다 커야 합니다.");
        }
    }

    // ========================================
    // 7. 이벤트 정보 검증
    // ========================================

    private void validateEvent(
            String content,
            String refType,
            String eventKey) {

        if (content == null
                || content.isBlank()
                || content.length() > 300) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "포인트 처리 사유가 올바르지 않습니다.");
        }

        if (eventKey == null
                || eventKey.isBlank()
                || eventKey.length() > 150) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "포인트 이벤트 정보가 올바르지 않습니다.");
        }

        if (refType != null
                && refType.length() > 30) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "포인트 참조 유형이 올바르지 않습니다.");
        }
    }

    // ========================================
    // 8. 사용자 조회용 DTO 변환
    // ========================================

    private PointHistoryResponseDto toResponseDto(
            PointHistory history) {

        return PointHistoryResponseDto.builder()

                .pointId(history.getPointId())

                .type(history.getType())

                .amount(history.getAmount())

                .balance(history.getBalance())

                .content(history.getContent())

                .refType(history.getRefType())

                .refId(history.getRefId())

                .createdAt(history.getCreatedAt())

                .build();
    }
}
