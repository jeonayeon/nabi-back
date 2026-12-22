package com.nabi.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.weakness.WeaknessAnalysisDto;
import com.nabi.dto.weakness.WeaknessAnalysisDto.Summary;
import com.nabi.dto.weakness.WeaknessAnalysisDto.WeakUnit;
import com.nabi.dto.weakness.WeaknessAnalysisDto.WrongReason;
import com.nabi.dto.weakness.WeaknessAnalysisDto.Reinforcement;

import com.nabi.repository.GradingResultRepository;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WeaknessAnalysisServiceImpl
        implements WeaknessAnalysisService {

    private final GradingResultRepository gradingResultRepository;

    // 최대 약점 단원 표시 개수
    private static final int MAX_WEAK_UNITS = 5;

    // 지원 과목
    private static final Map<String, String> SUBJECT_NAMES =
        Map.of(
            "MATH", "수학",
            "KOR", "국어",
            "ENG", "영어"
        );


    // ========================================
    // 1. 과목별 약점 분석 조회
    // ========================================
    @Override
    public WeaknessAnalysisDto getWeaknessAnalysis(
            Long memberId,
            String subjectCode
    ) {

        // 1-1. 회원 인증 확인
        if (memberId == null) {

            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "로그인이 필요합니다."
            );
        }


        // 1-2. 과목 코드 확인
        String targetSubject =
            normalizeSubjectCode(subjectCode);


        // 1-3. 실제 채점 기록 조회
        List<Object[]> rows =
            gradingResultRepository.findWeaknessAnalysis(
                memberId,
                targetSubject
            );


        // ========================================
        // 2. 통계 집계용 변수
        // ========================================

        long analyzedCount = 0;

        long correctCount = 0;

        long incorrectCount = 0;

        long resolvedCount = 0;

        long unresolvedCount = 0;


        // 채점 결과 중복 집계 방지
        Set<Long> processedResultIds =
            new HashSet<>();


        // 단원별 통계
        Map<String, UnitAccumulator> unitMap =
            new HashMap<>();


        // 전체 오답 원인별 개수
        Map<String, Long> reasonCounts =
            new HashMap<>();


        // ========================================
        // 3. 조회 결과 반복 및 통계 집계
        // ========================================

        for (Object[] row : rows) {

            // 3-1. 채점 결과 ID
            Long resultId = toLong(row[0]);

            if (resultId == null
                    || !processedResultIds.add(resultId)) {

                continue;
            }


            // 3-2. 조회 데이터 변환
            String unitName = toText(row[3]);

            boolean isCorrect =
                toBoolean(row[4]);

            Long wrongNoteId =
                toLong(row[5]);

            String wrongNoteStatus =
                toText(row[6]);

            String reasonType =
                normalizeReasonType(toText(row[7]));


            // 3-3. 전체 풀이 문항 수
            analyzedCount++;

            if (isCorrect) {

                correctCount++;

            } else {

                incorrectCount++;
            }


            // 3-4. 단원별 집계 객체
            UnitAccumulator unit = null;

            if (unitName != null) {

                unit = unitMap.computeIfAbsent(
                    unitName,
                    key -> new UnitAccumulator()
                );

                unit.solvedCount++;

                if (isCorrect) {

                    unit.correctCount++;

                } else {

                    unit.incorrectCount++;
                }
            }


            // 3-5. 정답 문항은 오답 분석 제외
            if (isCorrect) {

                continue;
            }


            // 3-6. 오답노트가 없는 경우
            if (wrongNoteId == null) {

                continue;
            }


            // 3-7. 오답노트 해결 상태 집계
            if ("RESOLVED".equals(wrongNoteStatus)) {

                resolvedCount++;

                if (unit != null) {

                    unit.resolvedCount++;
                }

            } else if ("ACTIVE".equals(wrongNoteStatus)) {

                unresolvedCount++;

                if (unit != null) {

                    unit.unresolvedCount++;
                }
            }


            // 3-8. 오답 원인별 집계
            if (reasonType != null) {

                reasonCounts.merge(
                    reasonType,
                    1L,
                    Long::sum
                );

                if (unit != null) {

                    unit.reasonCounts.merge(
                        reasonType,
                        1L,
                        Long::sum
                    );
                }
            }
        }


        // ========================================
        // 4. 전체 약점 분석 요약
        // ========================================

        long totalWrongCount =
            resolvedCount + unresolvedCount;


        BigDecimal accuracy =
            calculatePercentage(
                correctCount,
                analyzedCount
            );


        BigDecimal completionRate =
            calculatePercentage(
                resolvedCount,
                totalWrongCount
            );


        String topReasonType =
            findTopReason(reasonCounts);


        Summary summary = Summary.builder()

            .analyzedCount(analyzedCount)

            .correctCount(correctCount)

            .incorrectCount(incorrectCount)

            .accuracy(accuracy)

            .completionRate(completionRate)

            .topReasonType(topReasonType)

            .topReasonLabel(
                getReasonLabel(topReasonType)
            )

            .build();


        // ========================================
        // 5. 약점 단원 목록 생성
        // ========================================

        List<WeakUnit> weakUnits =
            buildWeakUnits(unitMap);


        // ========================================
        // 6. 오답 원인별 비율 생성
        // ========================================

        List<WrongReason> wrongReasons =
            buildWrongReasons(reasonCounts);


        // ========================================
        // 7. 보강 현황 생성
        // ========================================

        Reinforcement reinforcement =
            Reinforcement.builder()

                .totalWrongCount(totalWrongCount)

                .resolvedCount(resolvedCount)

                .unresolvedCount(unresolvedCount)

                .completionRate(completionRate)

                .build();


        // ========================================
        // 8. 조회 로그
        // ========================================

        log.info(
            "약점 분석 조회: memberId={}, subjectCode={}, "
                + "analyzedCount={}, incorrectCount={}, "
                + "resolvedCount={}, unresolvedCount={}",
            memberId,
            targetSubject,
            analyzedCount,
            incorrectCount,
            resolvedCount,
            unresolvedCount
        );


        // ========================================
        // 9. 최종 응답 반환
        // ========================================

        return WeaknessAnalysisDto.builder()

            .success(true)

            .subjectCode(targetSubject)

            .subjectName(
                SUBJECT_NAMES.get(targetSubject)
            )

            .summary(summary)

            .weakUnits(weakUnits)

            .wrongReasons(wrongReasons)

            .reinforcement(reinforcement)

            .message("약점 분석을 조회했습니다.")

            .build();
    }


    // ========================================
    // 10. 약점 단원 목록 생성
    // ========================================

    private List<WeakUnit> buildWeakUnits(
            Map<String, UnitAccumulator> unitMap
    ) {

        List<WeakUnit> units =
            new ArrayList<>();


        for (
            Map.Entry<String, UnitAccumulator> entry
                : unitMap.entrySet()
        ) {

            String unitName = entry.getKey();

            UnitAccumulator unit = entry.getValue();


            // 오답이 없는 단원은 제외
            if (unit.incorrectCount == 0) {

                continue;
            }


            String topReasonType =
                findTopReason(unit.reasonCounts);


            units.add(
                WeakUnit.builder()

                    .unitName(unitName)

                    .solvedCount(unit.solvedCount)

                    .correctCount(unit.correctCount)

                    .incorrectCount(unit.incorrectCount)

                    .accuracy(
                        calculatePercentage(
                            unit.correctCount,
                            unit.solvedCount
                        )
                    )

                    .resolvedCount(unit.resolvedCount)

                    .unresolvedCount(unit.unresolvedCount)

                    .topReasonType(topReasonType)

                    .topReasonLabel(
                        getReasonLabel(topReasonType)
                    )

                    .build()
            );
        }


        // 정답률 낮은 순 → 오답 많은 순 → 단원명 순
        units.sort(
            Comparator
                .comparing(WeakUnit::getAccuracy)

                .thenComparing(
                    WeakUnit::getIncorrectCount,
                    Comparator.reverseOrder()
                )

                .thenComparing(
                    WeakUnit::getUnitName
                )
        );


        // 최대 5개 단원 추출
        List<WeakUnit> result = units.stream()

            .limit(MAX_WEAK_UNITS)

            .collect(Collectors.toList());


        // 약점 순위 부여
        for (int i = 0; i < result.size(); i++) {

            result.get(i).setRank(i + 1);
        }

        return result;
    }


    // ========================================
    // 11. 오답 원인별 비율 계산
    // ========================================

    private List<WrongReason> buildWrongReasons(
            Map<String, Long> reasonCounts
    ) {

        long totalReasonCount =
            reasonCounts.values()

                .stream()

                .mapToLong(Long::longValue)

                .sum();


        return reasonCounts.entrySet()

            .stream()

            // 원인 발생 횟수 내림차순
            .sorted(
                Map.Entry
                    .<String, Long>comparingByValue()
                    .reversed()
                    .thenComparing(Map.Entry::getKey)
            )

            .map(entry ->

                WrongReason.builder()

                    .reasonType(entry.getKey())

                    .reasonLabel(
                        getReasonLabel(entry.getKey())
                    )

                    .count(entry.getValue())

                    .percentage(
                        calculatePercentage(
                            entry.getValue(),
                            totalReasonCount
                        )
                    )

                    .build()

            )

            .collect(Collectors.toList());
    }


    // ========================================
    // 12. 가장 많은 오답 원인 조회
    // ========================================

    private String findTopReason(
            Map<String, Long> reasonCounts
    ) {

        return reasonCounts.entrySet()

            .stream()

            .sorted(
                Map.Entry
                    .<String, Long>comparingByValue()
                    .reversed()
                    .thenComparing(Map.Entry::getKey)
            )

            .map(Map.Entry::getKey)

            .findFirst()

            .orElse(null);
    }


    // ========================================
    // 13. 백분율 계산
    // ========================================

    private BigDecimal calculatePercentage(
            long count,
            long total
    ) {

        if (total == 0) {

            return null;
        }

        return BigDecimal.valueOf(count)

            .multiply(BigDecimal.valueOf(100))

            .divide(
                BigDecimal.valueOf(total),
                2,
                RoundingMode.HALF_UP
            );
    }


    // ========================================
    // 14. 과목 코드 정규화 및 검증
    // ========================================

    private String normalizeSubjectCode(
            String subjectCode
    ) {

        String code =
            subjectCode == null
                || subjectCode.isBlank()

                ? "MATH"

                : subjectCode.trim()
                    .toUpperCase(Locale.ROOT);


        if (!SUBJECT_NAMES.containsKey(code)) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "지원하지 않는 과목입니다."
            );
        }

        return code;
    }


    // ========================================
    // 15. 오답 원인 코드 정규화
    // ========================================

    private String normalizeReasonType(
            String reasonType
    ) {

        if (reasonType == null
                || reasonType.isBlank()) {

            return null;
        }

        return reasonType.trim()
            .toUpperCase(Locale.ROOT);
    }


    // ========================================
    // 16. 오답 원인 한글 변환
    // ========================================

    private String getReasonLabel(
            String reasonType
    ) {

        if (reasonType == null) {

            return null;
        }

        switch (reasonType) {

            case "ANSWER_MISMATCH":

                return "풀이·답안 불일치";

            case "INSUFFICIENT_EVIDENCE":

                return "풀이 근거 부족";

            case "CONCEPT_ERROR":

                return "개념 이해 부족";

            case "CALCULATION_ERROR":

                return "계산 실수";

            case "CONDITION_MISSED":

                return "문제 조건 누락";

            case "BLANK":

                return "미응답";

            default:

                return "기타 원인";
        }
    }


    // ========================================
    // 17. Native Query 숫자 타입 변환
    // ========================================

    private Long toLong(Object value) {

        if (value == null) {

            return null;
        }

        if (value instanceof Number) {

            return ((Number) value).longValue();
        }

        return Long.valueOf(
            value.toString()
        );
    }


    // ========================================
    // 18. Native Query 문자열 타입 변환
    // ========================================

    private String toText(Object value) {

        if (value == null) {

            return null;
        }

        String text = value.toString().trim();

        return text.isEmpty()
            ? null
            : text;
    }


    // ========================================
    // 19. Native Query Boolean 타입 변환
    // ========================================

    private boolean toBoolean(Object value) {

        if (value instanceof Boolean) {

            return (Boolean) value;
        }

        if (value instanceof Number) {

            return ((Number) value)
                .intValue() != 0;
        }

        if (value != null) {

            String text =
                value.toString().trim();

            if ("1".equals(text)
                    || "true".equalsIgnoreCase(text)) {

                return true;
            }

            if ("0".equals(text)
                    || "false".equalsIgnoreCase(text)) {

                return false;
            }
        }

        throw new IllegalStateException(
            "정오답 데이터 타입이 올바르지 않습니다."
        );
    }


    // ========================================
    // 20. 단원별 임시 집계 객체
    // ========================================

    private static class UnitAccumulator {

        private long solvedCount = 0;

        private long correctCount = 0;

        private long incorrectCount = 0;

        private long resolvedCount = 0;

        private long unresolvedCount = 0;

        private final Map<String, Long> reasonCounts =
            new HashMap<>();
    }
}