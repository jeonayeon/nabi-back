package com.nabi.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.history.SolutionHistoryItemDto;
import com.nabi.dto.history.SolutionHistoryResponseDto;
import com.nabi.dto.history.SolutionHistorySummaryDto;
import com.nabi.repository.GradingResultRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SolutionHistoryServiceImpl
        implements SolutionHistoryService {

    private final GradingResultRepository gradingResultRepository;

    // 기본 페이지당 조회 개수
    private static final int DEFAULT_PAGE_SIZE = 20;

    // 최대 페이지당 조회 개수
    private static final int MAX_PAGE_SIZE = 100;

    // 날짜 기준
    private static final ZoneId ZONE_ID =
            ZoneId.of("Asia/Seoul");


    // ========================================
    // 1. 월간 풀이 통계 조회
    // ========================================

    @Override
    public SolutionHistorySummaryDto getSummary(
            Long memberId,
            Integer year,
            Integer month
    ) {

        validateMemberId(memberId);

        // 1-1. 현재 날짜 확인
        LocalDate today = LocalDate.now(ZONE_ID);

        // 1-2. 연도 및 월 기본값 설정
        int targetYear =
                year == null ? today.getYear() : year;

        int targetMonth =
                month == null ? today.getMonthValue() : month;

        // 1-3. 연도 및 월 유효성 검증
        if (targetYear < 1 || targetYear > 9998
                || targetMonth < 1 || targetMonth > 12) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "조회 연도 또는 월이 올바르지 않습니다."
            );
        }

        YearMonth targetYearMonth =
                YearMonth.of(targetYear, targetMonth);

        // 1-4. 월간 조회 범위 설정
        LocalDateTime startDateTime =
                targetYearMonth.atDay(1).atStartOfDay();

        LocalDateTime endDateTime =
                targetYearMonth.plusMonths(1)
                        .atDay(1)
                        .atStartOfDay();

        // 1-5. 기존 학습 통계 Repository 재사용
        List<Object[]> rows =
                gradingResultRepository.solutionHistoryTotals(
                        memberId,
                        startDateTime,
                        endDateTime
                );

        long solvedCount = 0L;
        long correctCount = 0L;

        // 1-6. 월간 풀이 문항 수 및 정답 수 집계
        for (Object[] row : rows) {

            Long solved = toLong(row[0]);
            Long correct = toLong(row[1]);

            solvedCount += solved == null ? 0L : solved;
            correctCount += correct == null ? 0L : correct;
        }

        // 1-7. 오답 수 계산
        long incorrectCount = solvedCount - correctCount;

        // 1-8. 정답률 계산
        BigDecimal accuracy =
                calculateAccuracy(correctCount, solvedCount);

        log.info(
                "월간 풀이 통계 조회: memberId={}, year={}, month={}, solvedCount={}",
                memberId,
                targetYear,
                targetMonth,
                solvedCount
        );

        // 1-9. DTO 반환
        return SolutionHistorySummaryDto.builder()
                .year(targetYear)
                .month(targetMonth)
                .solvedCount(solvedCount)
                .correctCount(correctCount)
                .incorrectCount(incorrectCount)
                .accuracy(accuracy)
                .build();
    }


    // ========================================
    // 2. 날짜별 풀이내역 조회
    // ========================================

    @Override
    public SolutionHistoryResponseDto getHistory(
            Long memberId,
            LocalDate date,
            String learningType,
            String subjectCode,
            String planType,
            String keyword,
            Integer page,
            Integer size
    ) {

        validateMemberId(memberId);

        // 2-1. 조회 날짜 설정
        LocalDate targetDate =
                date == null
                        ? LocalDate.now(ZONE_ID)
                        : date;

        // 2-2. 미래 날짜 조회 방지
        if (targetDate.isAfter(LocalDate.now(ZONE_ID))) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "미래 날짜의 풀이내역은 조회할 수 없습니다."
            );
        }

        // 2-3. 날짜 조회 범위 설정
        LocalDateTime startDateTime =
                targetDate.atStartOfDay();

        LocalDateTime endDateTime =
                targetDate.plusDays(1).atStartOfDay();

        // 2-4. 필터 및 검색어 정리
        String normalizedLearningType =
                normalizeFilter(learningType);

        String normalizedSubjectCode =
                normalizeFilter(subjectCode);

        String normalizedPlanType =
                normalizeFilter(planType);

        String normalizedKeyword =
                normalizeKeyword(keyword);

        // 2-5. 페이지 번호 설정
        int targetPage =
                page == null ? 0 : page;

        int targetSize =
                size == null ? DEFAULT_PAGE_SIZE : size;

        // 2-6. 페이지 유효성 검증
        if (targetPage < 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "페이지 번호는 0 이상이어야 합니다."
            );
        }

        if (targetSize < 1 || targetSize > MAX_PAGE_SIZE) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "페이지당 조회 개수는 1~100개여야 합니다."
            );
        }

        // 2-7. 페이지네이션 설정
        Pageable pageable =
                PageRequest.of(targetPage, targetSize);

        // 2-8. 풀이내역 조회
        Page<Object[]> resultPage =
                gradingResultRepository.findSolutionHistory(
                        memberId,
                        startDateTime,
                        endDateTime,
                        normalizedLearningType,
                        normalizedSubjectCode,
                        normalizedPlanType,
                        normalizedKeyword,
                        pageable
                );

        // 2-9. 조회 결과 DTO 변환
        List<SolutionHistoryItemDto> records =
                resultPage.getContent()
                        .stream()
                        .map(this::toHistoryItemDto)
                        .collect(Collectors.toList());

        log.info(
                "풀이내역 조회: memberId={}, date={}, totalCount={}, page={}",
                memberId,
                targetDate,
                resultPage.getTotalElements(),
                targetPage
        );

        // 2-10. 최종 응답 반환
        return SolutionHistoryResponseDto.builder()
                .success(true)
                .date(targetDate.toString())
                .records(records)
                .totalCount(resultPage.getTotalElements())
                .page(resultPage.getNumber())
                .size(resultPage.getSize())
                .totalPages(resultPage.getTotalPages())
                .hasNext(resultPage.hasNext())
                .message("풀이내역을 조회했습니다.")
                .build();
    }


    // ========================================
    // 3. Repository 조회 결과 DTO 변환
    // ========================================

    private SolutionHistoryItemDto toHistoryItemDto(
            Object[] row
    ) {

        return SolutionHistoryItemDto.builder()

                .resultId(toLong(row[0]))
                .attemptId(toLong(row[1]))
                .submissionId(toLong(row[2]))
                .questionId(toLong(row[3]))
                .questionNo(toStringValue(row[4]))

                .learningType(toStringValue(row[5]))
                .subjectCode(toStringValue(row[6]))
                .subjectName(toStringValue(row[7]))
                .unitName(toStringValue(row[8]))

                .questionText(toStringValue(row[9]))
                .isCorrect(toBoolean(row[10]))

                .studyId(toLong(row[11]))
                .planId(toLong(row[12]))
                .planType(toStringValue(row[13]))

                .finishedAt(toLocalDateTime(row[14]))
                .origin(toStringValue(row[15]))

                .build();
    }


    // ========================================
    // 4. 회원 ID 검증
    // ========================================

    private void validateMemberId(Long memberId) {

        if (memberId == null || memberId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 인증이 필요합니다."
            );
        }
    }


    // ========================================
    // 5. 필터 값 정리
    // ========================================

    private String normalizeFilter(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim();

        if ("ALL".equalsIgnoreCase(normalized)
                || "전체".equals(normalized)) {

            return null;
        }

        return normalized;
    }


    // ========================================
    // 6. 검색어 정리
    // ========================================

    private String normalizeKeyword(String keyword) {

        if (keyword == null || keyword.isBlank()) {
            return null;
        }

        String normalized = keyword.trim();

        if (normalized.length() > 200) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "검색어는 200자 이하로 입력해 주세요."
            );
        }

        return normalized;
    }


    // ========================================
    // 7. 정답률 계산
    // ========================================

    private BigDecimal calculateAccuracy(
            long correctCount,
            long solvedCount
    ) {

        if (solvedCount == 0) {
            return null;
        }

        return BigDecimal.valueOf(correctCount)
                .multiply(BigDecimal.valueOf(100))
                .divide(
                        BigDecimal.valueOf(solvedCount),
                        2,
                        RoundingMode.HALF_UP
                );
    }


    // ========================================
    // 8. Long 타입 변환
    // ========================================

    private Long toLong(Object value) {

        if (value == null) {
            return null;
        }

        if (value instanceof Number) {
            return ((Number) value).longValue();
        }

        return Long.valueOf(value.toString());
    }


    // ========================================
    // 9. String 타입 변환
    // ========================================

    private String toStringValue(Object value) {

        return value == null
                ? null
                : value.toString();
    }


    // ========================================
    // 10. Boolean 타입 변환
    // ========================================

    private Boolean toBoolean(Object value) {

        if (value == null) {
            return null;
        }

        if (value instanceof Boolean) {
            return (Boolean) value;
        }

        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }

        String text = value.toString().trim();

        if ("1".equals(text)
                || "true".equalsIgnoreCase(text)) {
            return true;
        }

        if ("0".equals(text)
                || "false".equalsIgnoreCase(text)) {
            return false;
        }

        throw new IllegalArgumentException(
                "정오답 데이터를 변환할 수 없습니다."
        );
    }


    // ========================================
    // 11. LocalDateTime 타입 변환
    // ========================================

    private LocalDateTime toLocalDateTime(Object value) {

        if (value == null) {
            return null;
        }

        if (value instanceof LocalDateTime) {

            return (LocalDateTime) value;
        }

        if (value instanceof Timestamp) {

            return ((Timestamp) value).toLocalDateTime();
        }

        return LocalDateTime.parse(
                value.toString().replace(" ", "T")
        );
    }

}