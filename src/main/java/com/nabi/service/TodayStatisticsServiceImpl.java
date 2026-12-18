package com.nabi.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import java.sql.Timestamp;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nabi.dto.today.TodayStatisticsDto;
import com.nabi.dto.today.TodayStatisticsDto.Summary;
import com.nabi.dto.today.TodayStatisticsDto.WeeklyDay;
import com.nabi.dto.today.TodayStatisticsDto.ScoreInfo;

import com.nabi.entity.MockScore;

import com.nabi.repository.GradingResultRepository;
import com.nabi.repository.SchoolScoreSubjectRepository;
import com.nabi.repository.MockScoreRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TodayStatisticsServiceImpl
        implements TodayStatisticsService {

    private final GradingResultRepository gradingResultRepository;

    private final SchoolScoreSubjectRepository schoolScoreSubjectRepository;

    private final MockScoreRepository mockScoreRepository;

    private static final ZoneId SEOUL =
        ZoneId.of("Asia/Seoul");


    // ========================================
    // 1. 전체 학습 통계 조회
    // ========================================

    @Override
    public TodayStatisticsDto getStatistics(Long memberId) {

        LocalDateTime now = LocalDateTime.now(SEOUL);

        LocalDate today = now.toLocalDate();

        LocalDate weekStart = today.with(
            TemporalAdjusters.previousOrSame(
                DayOfWeek.MONDAY
            )
        );

        LocalDate weekEnd = weekStart.plusDays(6);

        LocalDate previousWeekStart =
            weekStart.minusWeeks(1);

        LocalDateTime currentStart =
            weekStart.atStartOfDay();

        LocalDateTime previousStart =
            previousWeekStart.atStartOfDay();

        LocalDateTime previousCutoff =
            now.minusWeeks(1);


        // ========================================
        // 2. 이번 주 및 지난주 학습 기록 조회
        // ========================================

        List<Object[]> rows =
    	    gradingResultRepository.findLearningStatisticsBySubject(
    	        memberId,
    	        previousStart,
    	        now
    	    );


        // 요일별 학습량

        long[] currentDays = new long[7];

        long[] previousDays = new long[7];


        // 이번 주 과목별 학습량

        long[] koreanDays = new long[7];

        long[] mathDays = new long[7];

        long[] englishDays = new long[7];


        // 이번 주 전체 통계

        long solvedCount = 0;

        long correctCount = 0;


        // 지난주 동일 기간 통계

        long previousSolvedCount = 0;

        long previousCorrectCount = 0;


        // ========================================
        // 3. 조회 결과 집계
        // ========================================

        for (Object[] row : rows) {

            LocalDateTime finishedAt =
                toLocalDateTime(row[0]);

            long solved =
                ((Number) row[1]).longValue();

            long correct =
                ((Number) row[2]).longValue();

            int dayIndex =
                finishedAt.getDayOfWeek().getValue() - 1;


         // 이번 주 기록

            if (!finishedAt.isBefore(currentStart)) {

                currentDays[dayIndex] += solved;

                solvedCount += solved;

                correctCount += correct;


                // 과목별 풀이 문항 집계
                String subjectCode = String.valueOf(row[3]);

                switch (subjectCode) {

                    case "KOR":
                    case "KOREAN":

                        koreanDays[dayIndex] += solved;
                        break;

                    case "MATH":

                        mathDays[dayIndex] += solved;
                        break;

                    case "ENG":
                    case "ENGLISH":

                        englishDays[dayIndex] += solved;
                        break;

                    default:
                        break;
                }

            } else {

                // 지난주 전체 그래프용 기록

                previousDays[dayIndex] += solved;


                // 지난주 동일 시각까지 비교

                if (finishedAt.isBefore(previousCutoff)) {

                    previousSolvedCount += solved;

                    previousCorrectCount += correct;
                }
            }
        }


        // ========================================
        // 4. 정답률 계산
        // ========================================

        BigDecimal accuracy =
            calculateAccuracy(
                correctCount,
                solvedCount
            );

        BigDecimal previousAccuracy =
            calculateAccuracy(
                previousCorrectCount,
                previousSolvedCount
            );

        BigDecimal accuracyDifference = null;

        if (accuracy != null &&
            previousAccuracy != null) {

            accuracyDifference =
                accuracy.subtract(previousAccuracy);
        }


        // ========================================
        // 5. 학습 요약 DTO 생성
        // ========================================

        Summary summary = Summary.builder()

            .solvedCount(solvedCount)

            .correctCount(correctCount)

            .accuracy(accuracy)

            .previousSolvedCount(previousSolvedCount)

            .previousCorrectCount(previousCorrectCount)

            .previousAccuracy(previousAccuracy)

            .solvedDifference(
                solvedCount - previousSolvedCount
            )

            .accuracyDifference(accuracyDifference)

            .build();


        // ========================================
        // 6. 요일별 차트 데이터 생성
        // ========================================

        List<WeeklyDay> weekly = new ArrayList<>();

        for (int i = 0; i < 7; i++) {

            LocalDate date = weekStart.plusDays(i);

            Long current = null;

            // 미래 날짜는 null 처리

            if (!date.isAfter(today)) {

                current = currentDays[i];
            }

            weekly.add(
        	    WeeklyDay.builder()

        	        .day(date.getDayOfWeek().name())

        	        .date(date)

        	        .current(current)

        	        .previous(previousDays[i])

        	        .korean(koreanDays[i])

        	        .math(mathDays[i])

        	        .english(englishDays[i])

        	        .build()
        	);
        }


        // ========================================
        // 7. 내신 및 모의고사 성적 조회
        // ========================================

        ScoreInfo schoolScore =
            getSchoolScore(memberId);

        ScoreInfo mockScore =
            getMockScore(memberId, today);


        // ========================================
        // 8. 최종 응답 생성
        // ========================================

        return TodayStatisticsDto.builder()

            .success(true)

            .today(today)

            .weekStart(weekStart)

            .weekEnd(weekEnd)

            .summary(summary)

            .weekly(weekly)

            .schoolScore(schoolScore)

            .mockScore(mockScore)

            .build();
    }


    // ========================================
    // 9. 정답률 계산
    // ========================================

    private BigDecimal calculateAccuracy(
        long correct,
        long solved
    ) {

        if (solved == 0) {
            return null;
        }

        return BigDecimal.valueOf(correct)

            .multiply(BigDecimal.valueOf(100))

            .divide(
                BigDecimal.valueOf(solved),
                1,
                RoundingMode.HALF_UP
            );
    }


    // ========================================
    // 10. 내신 전체 가중 평균 조회
    // ========================================

    private ScoreInfo getSchoolScore(Long memberId) {

        Double average =
            schoolScoreSubjectRepository
                .naesinTotalAvg(memberId);

        if (average == null ||
            !Double.isFinite(average) ||
            average < 1 ||
            average > 9) {

            return ScoreInfo.builder()
                .hasData(false)
                .build();
        }

        return ScoreInfo.builder()

            .hasData(true)

            .averageGrade(
                BigDecimal.valueOf(average)
                    .setScale(2, RoundingMode.HALF_UP)
            )

            .build();
    }


    // ========================================
    // 11. 최근 모의고사 평균 조회
    // ========================================

    private ScoreInfo getMockScore(
        Long memberId,
        LocalDate today
    ) {

        MockScore latestMock =
            mockScoreRepository
                .findByMember_MemberIdOrderByExamDateDesc(
                    memberId
                )

                .stream()

                // 모의고사만 포함
                .filter(item ->
                    "MOCK".equals(item.getExamKind())
                )

                // 미래 시험 제외
                .filter(item ->
                    !item.getExamDate().isAfter(today)
                )

                // 응시 날짜, ID 기준 최신 시험
                .max(
                    Comparator
                        .comparing(MockScore::getExamDate)
                        .thenComparing(MockScore::getMockId)
                )

                .orElse(null);

        if (latestMock == null) {

            return ScoreInfo.builder()
                .hasData(false)
                .build();
        }

        BigDecimal average =
            latestMock.getAvgGrade();

        boolean hasData =
            average != null &&
            average.compareTo(BigDecimal.ONE) >= 0 &&
            average.compareTo(BigDecimal.valueOf(9)) <= 0;

        return ScoreInfo.builder()

            .hasData(hasData)

            .averageGrade(
                hasData
                    ? average.setScale(
                        2,
                        RoundingMode.HALF_UP
                    )
                    : null
            )

            .examName(latestMock.getExamName())

            .examDate(latestMock.getExamDate())

            .build();
    }


    // ========================================
    // 12. Native Query 날짜 타입 변환
    // ========================================

    private LocalDateTime toLocalDateTime(Object value) {

        if (value instanceof LocalDateTime) {

            return (LocalDateTime) value;
        }

        if (value instanceof Timestamp) {

            return ((Timestamp) value)
                .toLocalDateTime();
        }

        throw new IllegalStateException(
            "채점 완료 시간의 데이터 타입이 올바르지 않습니다."
        );
    }

}