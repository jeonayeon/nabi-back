package com.nabi.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.dto.weakness.WeaknessResponseDto;
import com.nabi.dto.weakness.WeaknessResponseDto.UnitWeakness;
import com.nabi.repository.GradingResultRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class WeaknessServiceImpl
        implements WeaknessService {

    private final GradingResultRepository
        gradingResultRepository;

    private static final int MAX_RETRY_COUNT = 3;


    // ========================================
    // 1. 단원별 통계 임시 집계 객체
    // ========================================

    private static class UnitAccumulator {

        private final String subjectCode;

        private final String unitName;

        private long solvedCount;

        private long correctCount;

        private final Set<Long> unresolvedIds =
            new LinkedHashSet<>();

        private final Set<Long> retryableIds =
            new LinkedHashSet<>();

        private UnitAccumulator(
            String subjectCode,
            String unitName
        ) {

            this.subjectCode = subjectCode;

            this.unitName = unitName;
        }

    }


    // ========================================
    // 2. 회원별 약점 분석 조회
    // ========================================

    @Override
    public WeaknessResponseDto getWeakness(
        Long memberId
    ) {

        List<Object[]> rows =
            gradingResultRepository
                .findWeaknessStatistics(memberId);


        // 과목 + 단원별 그룹화

        Map<List<String>, UnitAccumulator> groups =
            new LinkedHashMap<>();


        // ========================================
        // 3. 조회 데이터 집계
        // ========================================

        for (Object[] row : rows) {

            String subjectCode =
                row[0] == null
                    ? "UNKNOWN"
                    : row[0].toString();

            String unitName =
                row[1] == null
                    ? ""
                    : row[1].toString().trim();

            if (unitName.isEmpty()) {
                continue;
            }

            boolean isCorrect =
                toBoolean(row[2]);


            // 과목 + 단원명 복합 키

            List<String> key = List.of(
                subjectCode,
                unitName
            );


            UnitAccumulator unit =
                groups.computeIfAbsent(

                    key,

                    k -> new UnitAccumulator(
                        subjectCode,
                        unitName
                    )

                );


            // 전체 문항 수

            unit.solvedCount++;


            // 정답 문항 수

            if (isCorrect) {

                unit.correctCount++;

                continue;

            }


            // 오답노트가 없는 경우

            if (row[3] == null) {
                continue;
            }


            Long wrongNoteId =
                ((Number) row[3]).longValue();

            String status =
                row[4] == null
                    ? ""
                    : row[4].toString();

            int retryCount =
                row[5] instanceof Number
                    ? ((Number) row[5]).intValue()
                    : -1;


            // 해결된 오답은 집계 제외

            if (!"ACTIVE".equals(status)) {
                continue;
            }


            // 미해결 오답 ID 저장

            unit.unresolvedIds.add(wrongNoteId);


            // 재풀이 가능 오답 ID 저장

            if (
                retryCount >= 0 &&
                retryCount < MAX_RETRY_COUNT
            ) {

                unit.retryableIds.add(
                    wrongNoteId
                );

            }

        }


        // ========================================
        // 4. 단원별 응답 DTO 생성
        // ========================================

        List<UnitWeakness> units =
            groups.values()

                .stream()

                .map(this::toUnitWeakness)

                .sorted(

                    // 정답률 낮은 순

                    Comparator
                        .comparingDouble(
                            UnitWeakness::getAccuracy
                        )

                        // 미해결 오답 많은 순

                        .thenComparing(

                            Comparator
                                .comparingLong(
                                    UnitWeakness::
                                        getUnresolvedCount
                                )
                                .reversed()

                        )

                        // 과목 및 단원명 기준

                        .thenComparing(
                            UnitWeakness::getSubjectCode
                        )

                        .thenComparing(
                            UnitWeakness::getUnitName
                        )

                )

                .collect(Collectors.toList());


        // ========================================
        // 5. 전체 학습 통계 집계
        // ========================================

        long totalSolvedCount =
            units.stream()

                .mapToLong(
                    UnitWeakness::getSolvedCount
                )

                .sum();


        long totalUnresolvedCount =
            units.stream()

                .mapToLong(
                    UnitWeakness::getUnresolvedCount
                )

                .sum();


        long totalRetryableCount =
            units.stream()

                .mapToLong(
                    UnitWeakness::getRetryableCount
                )

                .sum();


        // ========================================
        // 6. 최종 응답
        // ========================================

        return WeaknessResponseDto.builder()

            .success(true)

            .totalSolvedCount(
                totalSolvedCount
            )

            .totalUnresolvedCount(
                totalUnresolvedCount
            )

            .totalRetryableCount(
                totalRetryableCount
            )

            .units(units)

            .build();

    }


    // ========================================
    // 7. 단원별 DTO 변환
    // ========================================

    private UnitWeakness toUnitWeakness(
        UnitAccumulator unit
    ) {

        double accuracy =
            unit.solvedCount > 0

                ? Math.round(
                    unit.correctCount * 1000.0
                    / unit.solvedCount
                ) / 10.0

                : 0;


        return UnitWeakness.builder()

            .subjectCode(unit.subjectCode)

            .unitName(unit.unitName)

            .solvedCount(unit.solvedCount)

            .correctCount(unit.correctCount)

            .incorrectCount(
                unit.solvedCount
                - unit.correctCount
            )

            .accuracy(accuracy)

            .unresolvedCount(
                unit.unresolvedIds.size()
            )

            .retryableCount(
                unit.retryableIds.size()
            )

            .retryableWrongNoteIds(
                new ArrayList<>(
                    unit.retryableIds
                )
            )

            .build();

    }


    // ========================================
    // 8. Native Query Boolean 변환
    // ========================================

    private boolean toBoolean(Object value) {

        if (value instanceof Boolean) {

            return (Boolean) value;

        }

        if (value instanceof Number) {

            return ((Number) value)
                .intValue() != 0;

        }

        if (value instanceof byte[]) {

            byte[] bytes = (byte[]) value;

            return bytes.length == 1
                && bytes[0] == 1;

        }

        throw new IllegalStateException(
            "정답 여부 데이터 타입이 올바르지 않습니다."
        );

    }

}