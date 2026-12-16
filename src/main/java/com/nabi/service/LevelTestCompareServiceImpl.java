
package com.nabi.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.nabi.dto.leveltest.LevelTestCompareResponseDto;
import com.nabi.dto.leveltest.LevelTestCompareResponseDto.ComparisonSession;
import com.nabi.dto.leveltest.LevelTestCompareResponseDto.SubjectComparison;
import com.nabi.dto.leveltest.LevelTestCompareResponseDto.ScorePoint;
import com.nabi.dto.leveltest.LevelTestCompareResponseDto.UnitTrend;
import com.nabi.dto.leveltest.LevelTestCompareResponseDto.UnitScore;
import com.nabi.dto.leveltest.LevelTestCompareResponseDto.WeakUnit;

import com.nabi.dto.leveltest.LevelTestHistoryResponseDto;
import com.nabi.dto.leveltest.LevelTestHistoryResponseDto.HistoryItem;
import com.nabi.dto.leveltest.LevelTestHistoryResponseDto.SubjectResult;

import com.nabi.entity.LevelTestAnswer;
import com.nabi.entity.LevelTestSessionQuestion;
import com.nabi.entity.Question;

import com.nabi.repository.LevelTestSessionQuestionRepository;
import com.nabi.repository.LevelTestAnswerRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LevelTestCompareServiceImpl
        implements LevelTestCompareService {

    private final LevelTestHistoryService levelTestHistoryService;

    private final LevelTestSessionQuestionRepository
            sessionQuestionRepository;

    private final LevelTestAnswerRepository answerRepository;


    // ========================================
    // 공통 설정
    // ========================================

    // 기준 시험을 포함한 최대 비교 횟수
    private static final int MAX_COMPARE_COUNT = 5;

    // 비교 가능한 최소 응시 횟수
    private static final int MIN_COMPARE_COUNT = 2;

    // 취약 단원 정답률 기준
    private static final BigDecimal WEAK_RATE =
            BigDecimal.valueOf(50);

    private static final String CAUTION =
            "시험별 문제 구성과 난이도가 다를 수 있으므로 "
            + "정답률 변화는 참고 자료로 활용해 주세요. "
            + "단원별 출제 문항 수가 적거나 미응답이 많으면 "
            + "실제 학습 수준을 정확하게 판단하기 어렵습니다.";


    // ========================================
    // 1. 레벨테스트 결과 비교 조회
    // ========================================

    @Override
    public LevelTestCompareResponseDto getCompare(
            Long memberId,
            Long sessionId
    ) {

        // 1-1. 회원 인증 확인
        if (memberId == null || memberId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "회원 인증이 필요합니다."
            );
        }


        // 1-2. 기존 응시 기록 Service 재사용
        LevelTestHistoryResponseDto historyResponse =
                levelTestHistoryService.getHistory(memberId);

        List<HistoryItem> histories =
                historyResponse.getHistories();


        // 1-3. AI 분석 완료 기록만 추출
        List<HistoryItem> completedHistories =
                histories.stream()

                        .filter(item ->
                                "COMPLETED".equals(
                                        item.getStatus()
                                )
                                && item.getCompletedAt() != null
                        )

                        .collect(Collectors.toList());


        // 1-4. 기준 시험 선택
        HistoryItem baseHistory =
                resolveBaseHistory(
                        histories,
                        completedHistories,
                        sessionId
                );


        // 1-5. 선택 가능한 기준 시험 목록 구성
        List<ComparisonSession> availableSessions =
                completedHistories.stream()

                        .map(this::buildComparisonSession)

                        .collect(Collectors.toList());


        // 1-6. 분석 완료 기록이 없는 경우
        if (baseHistory == null) {

            return LevelTestCompareResponseDto.builder()

                    .success(true)

                    .canCompare(false)

                    .baseSessionId(null)

                    .comparisonCount(0)

                    .baseSession(null)

                    .availableSessions(availableSessions)

                    .comparisonSessions(Collections.emptyList())

                    .subjectComparisons(Collections.emptyList())

                    .caution(CAUTION)

                    .message(
                            "아직 비교할 수 있는 응시 기록이 없습니다."
                    )

                    .build();
        }


        // 1-7. 동일 조건의 비교 대상 시험 조회
        List<HistoryItem> comparisonHistories =
                findComparisonHistories(
                        completedHistories,
                        baseHistory
                );


        // 1-8. 비교 가능 여부
        boolean canCompare =
                comparisonHistories.size()
                        >= MIN_COMPARE_COUNT;


        // 1-9. 비교 시험 정보 구성
        List<ComparisonSession> comparisonSessions =
                comparisonHistories.stream()

                        .map(this::buildComparisonSession)

                        .collect(Collectors.toList());


        // 1-10. 시험별 실제 단원 성취도 집계
        Map<Long, Map<String, Map<String, UnitCount>>>
                sessionUnitMap = new LinkedHashMap<>();

        for (HistoryItem history : comparisonHistories) {

            sessionUnitMap.put(

                    history.getSessionId(),

                    buildSessionUnitMap(
                            memberId,
                            history.getSessionId()
                    )
            );
        }


        // 1-11. 과목별 비교 결과 생성
        List<SubjectComparison> subjectComparisons =
                new ArrayList<>();

        for (int i = 0;
                i < baseHistory.getSubjects().size();
                i++) {

            String subjectCode =
                    baseHistory.getSubjects().get(i);

            String subjectName =
                    baseHistory.getSubjectNames().get(i);

            SubjectComparison subjectComparison =
                    buildSubjectComparison(

                            subjectCode,

                            subjectName,

                            comparisonHistories,

                            sessionUnitMap
                    );

            subjectComparisons.add(subjectComparison);
        }


        // 1-12. 최종 응답 반환
        return LevelTestCompareResponseDto.builder()

                .success(true)

                .canCompare(canCompare)

                .baseSessionId(
                        baseHistory.getSessionId()
                )

                .comparisonCount(
                        comparisonHistories.size()
                )

                .baseSession(
                        buildComparisonSession(baseHistory)
                )

                .availableSessions(availableSessions)

                .comparisonSessions(comparisonSessions)

                .subjectComparisons(subjectComparisons)

                .caution(CAUTION)

                .message(

                        canCompare

                        ? "레벨테스트 비교 결과를 조회했습니다."

                        : "동일 조건의 이전 응시 기록이 없습니다."
                )

                .build();
    }


    // ========================================
    // 2. 기준 시험 조회
    // ========================================

    private HistoryItem resolveBaseHistory(

            List<HistoryItem> histories,

            List<HistoryItem> completedHistories,

            Long sessionId

    ) {

        // 세션 ID가 없으면 최근 분석 완료 시험 사용
        if (sessionId == null) {

            return completedHistories.isEmpty()

                    ? null

                    : completedHistories.get(0);
        }


        // 로그인 회원의 응시 기록에서만 조회
        HistoryItem selected = histories.stream()

                .filter(item ->
                        Objects.equals(
                                item.getSessionId(),
                                sessionId
                        )
                )

                .findFirst()

                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "레벨테스트 응시 기록을 찾을 수 없습니다."
                        )
                );


        // AI 분석 완료된 시험만 비교 허용
        if (!"COMPLETED".equals(selected.getStatus())
                || selected.getCompletedAt() == null) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "AI 분석이 완료된 시험만 비교할 수 있습니다."
            );
        }

        return selected;
    }


    // ========================================
    // 3. 비교 대상 시험 조회
    // ========================================

    private List<HistoryItem> findComparisonHistories(

            List<HistoryItem> completedHistories,

            HistoryItem baseHistory

    ) {

        List<HistoryItem> results =
                new ArrayList<>();

        // 기준 시험은 반드시 포함
        results.add(baseHistory);

        boolean foundBase = false;


        // 기존 History 조회 결과는 최신 응시순
        for (HistoryItem item : completedHistories) {

            if (Objects.equals(
                    item.getSessionId(),
                    baseHistory.getSessionId()
            )) {

                foundBase = true;

                continue;
            }


            // 기준 시험보다 최근 시험은 제외
            if (!foundBase) {

                continue;
            }


            // 동일 조건의 이전 시험만 포함
            if (isComparable(baseHistory, item)) {

                results.add(item);
            }


            if (results.size() >= MAX_COMPARE_COUNT) {

                break;
            }
        }


        // 그래프 및 표는 과거 → 현재 순서
        Collections.reverse(results);

        return results;
    }


    // ========================================
    // 4. 비교 조건 검증
    // ========================================

    private boolean isComparable(

            HistoryItem base,

            HistoryItem previous

    ) {

        // 동일 세션 제외
        if (Objects.equals(
                base.getSessionId(),
                previous.getSessionId()
        )) {

            return false;
        }


        // 동일 학년
        if (!Objects.equals(
                base.getGradeLevel(),
                previous.getGradeLevel()
        )) {

            return false;
        }


        // 동일 학습 목표
        if (!Objects.equals(
                base.getGoal(),
                previous.getGoal()
        )) {

            return false;
        }


        // 동일 과목 구성
        if (!new HashSet<>(base.getSubjects())

                .equals(
                        new HashSet<>(
                                previous.getSubjects()
                        )
                )) {

            return false;
        }


        // 동일 응시 범위
        if (!Objects.equals(
                base.getScopes(),
                previous.getScopes()
        )) {

            return false;
        }


        // 전체 문항 수 일치
        if (!Objects.equals(
                base.getTotalQuestionCount(),
                previous.getTotalQuestionCount()
        )) {

            return false;
        }


        return base.getScoreRate() != null
                && previous.getScoreRate() != null;
    }


    // ========================================
    // 5. 시험 정보 DTO 구성
    // ========================================

    private ComparisonSession buildComparisonSession(
            HistoryItem item
    ) {

        return ComparisonSession.builder()

                .sessionId(item.getSessionId())

                .gradeLevel(item.getGradeLevel())

                .gradeName(item.getGradeName())

                .goal(item.getGoal())

                .goalName(item.getGoalName())

                .scopes(item.getScopes())

                .subjects(item.getSubjects())

                .subjectNames(item.getSubjectNames())

                .startedAt(item.getStartedAt())

                .completedAt(item.getCompletedAt())

                .totalQuestionCount(
                        item.getTotalQuestionCount()
                )

                .correctCount(item.getCorrectCount())

                .scoreRate(item.getScoreRate())

                .elapsedSeconds(item.getElapsedSeconds())

                .overallLevel(item.getOverallLevel())

                .canCompare(item.getCanCompare())

                .build();
    }


    // ========================================
    // 6. 시험별 과목 및 단원 성취도 집계
    // ========================================

    private Map<String, Map<String, UnitCount>>
            buildSessionUnitMap(

                    Long memberId,

                    Long sessionId

            ) {

        // 6-1. 실제 출제 문항 조회
        List<LevelTestSessionQuestion> sessionQuestions =
                sessionQuestionRepository
                        .findSessionQuestions(
                                sessionId,
                                memberId
                        );


        // 6-2. 해당 시험의 학생 답안 조회
        List<LevelTestAnswer> answers =
                answerRepository
                        .findBySessionQuestion_Session_SessionId(
                                sessionId
                        );


        // 6-3. 출제 문항 ID 기준 답안 매핑
        Map<Long, LevelTestAnswer> answerMap =
                new HashMap<>();

        for (LevelTestAnswer answer : answers) {

            Long sessionQuestionId =
                    answer.getSessionQuestion()
                            .getSessionQuestionId();

            if (answerMap.putIfAbsent(
                    sessionQuestionId,
                    answer
            ) != null) {

                throw new IllegalStateException(
                        "동일 레벨테스트 문항에 중복 답안이 존재합니다."
                );
            }
        }


        // 과목 → 단원 → 집계 결과
        Map<String, Map<String, UnitCount>> subjectMap =
                new LinkedHashMap<>();


        // 6-4. 전체 출제 문항 반복
        for (LevelTestSessionQuestion sessionQuestion
                : sessionQuestions) {

            Question question =
                    sessionQuestion.getQuestion();

            String subjectCode =
                    question.getSubjectCode()
                            .getSubjectCode();

            String unitName =
                    question.getUnitName();


            if (unitName == null || unitName.isBlank()) {

                unitName = "미분류 단원";

            } else {

                unitName = unitName.trim();
            }


            // 과목별 단원 Map 생성
            Map<String, UnitCount> unitMap =
                    subjectMap.computeIfAbsent(

                            subjectCode,

                            key -> new LinkedHashMap<>()
                    );


            // 단원별 집계 객체 생성
            UnitCount unitCount =
                    unitMap.computeIfAbsent(

                            unitName,

                            key -> new UnitCount()
                    );


            // 전체 출제 문항 수 증가
            unitCount.totalQuestionCount++;


            // 학생 답안 조회
            LevelTestAnswer answer =
                    answerMap.get(
                            sessionQuestion
                                    .getSessionQuestionId()
                    );


            // 정답 문항만 정답 수 증가
            if (answer != null

                    && answer.getStudentAnswer() != null

                    && !"UNKNOWN".equals(
                            answer.getStudentAnswer()
                    )

                    && Boolean.TRUE.equals(
                            answer.getIsCorrect()
                    )) {

                unitCount.correctCount++;
            }
        }

        return subjectMap;
    }


    // ========================================
    // 7. 과목별 비교 결과 생성
    // ========================================

    private SubjectComparison buildSubjectComparison(

            String subjectCode,

            String subjectName,

            List<HistoryItem> comparisonHistories,

            Map<Long, Map<String, Map<String, UnitCount>>>
                    sessionUnitMap

    ) {

        // 7-1. 정답률 그래프 데이터
        List<ScorePoint> scoreTrend =
                buildScoreTrend(
                        subjectCode,
                        comparisonHistories
                );


        // 7-2. 첫 번째 비교 시험 정답률
        BigDecimal previousScoreRate =
                scoreTrend.size() < MIN_COMPARE_COUNT

                ? null

                : scoreTrend.get(0).getScoreRate();


        // 7-3. 기준 시험 정답률
        BigDecimal currentScoreRate =
                scoreTrend.isEmpty()

                ? null

                : scoreTrend.get(
                        scoreTrend.size() - 1
                ).getScoreRate();


        // 7-4. 정답률 변화
        BigDecimal scoreChange =
                calculateChange(
                        previousScoreRate,
                        currentScoreRate
                );


        // 7-5. 단원별 정답률 추이
        List<UnitTrend> unitTrends =
                buildUnitTrends(

                        subjectCode,

                        comparisonHistories,

                        sessionUnitMap
                );


        // 7-6. 반복 취약 단원 추출
        List<WeakUnit> persistentWeakUnits =
                buildPersistentWeakUnits(

                        subjectCode,

                        subjectName,

                        unitTrends
                );


        return SubjectComparison.builder()

                .subjectCode(subjectCode)

                .subjectName(subjectName)

                .comparisonCount(
                        comparisonHistories.size()
                )

                .previousScoreRate(previousScoreRate)

                .currentScoreRate(currentScoreRate)

                .scoreChange(scoreChange)

                .scoreTrend(scoreTrend)

                .unitTrends(unitTrends)

                .persistentWeakUnits(persistentWeakUnits)

                .build();
    }


    // ========================================
    // 8. 정답률 그래프 데이터 구성
    // ========================================

    private List<ScorePoint> buildScoreTrend(

            String subjectCode,

            List<HistoryItem> comparisonHistories

    ) {

        List<ScorePoint> scoreTrend =
                new ArrayList<>();


        for (HistoryItem history : comparisonHistories) {

            SubjectResult subjectResult =
                    history.getSubjectResults()

                            .stream()

                            .filter(item ->
                                    Objects.equals(
                                            item.getSubjectCode(),
                                            subjectCode
                                    )
                            )

                            .findFirst()

                            .orElseThrow(() ->
                                    new IllegalStateException(
                                            "과목별 채점 결과가 존재하지 않습니다."
                                    )
                            );


            ScorePoint point =
                    ScorePoint.builder()

                            .sessionId(
                                    history.getSessionId()
                            )

                            .startedAt(
                                    history.getStartedAt()
                            )

                            .totalQuestionCount(
                                    subjectResult
                                            .getTotalQuestionCount()
                            )

                            .correctCount(
                                    subjectResult
                                            .getCorrectCount()
                            )

                            .scoreRate(
                                    subjectResult
                                            .getScoreRate()
                            )

                            // 다과목 시험에서는 과목별 시간이 아닌
                            // 전체 시험의 소요 시간
                            .elapsedSeconds(
                                    history.getElapsedSeconds()
                            )

                            .build();


            scoreTrend.add(point);
        }

        return scoreTrend;
    }


    // ========================================
    // 9. 단원별 성취도 추이 구성
    // ========================================

    private List<UnitTrend> buildUnitTrends(

            String subjectCode,

            List<HistoryItem> comparisonHistories,

            Map<Long, Map<String, Map<String, UnitCount>>>
                    sessionUnitMap

    ) {

        // 9-1. 모든 비교 시험의 단원 목록 수집
        Set<String> unitNames =
                new LinkedHashSet<>();

        for (HistoryItem history : comparisonHistories) {

            Map<String, UnitCount> unitMap =
                    getSubjectUnitMap(

                            sessionUnitMap,

                            history.getSessionId(),

                            subjectCode
                    );

            unitNames.addAll(unitMap.keySet());
        }


        // 9-2. 단원별 추이 생성
        List<UnitTrend> unitTrends =
                new ArrayList<>();

        for (String unitName : unitNames) {

            List<UnitScore> scores =
                    new ArrayList<>();


            // 모든 시험에서 해당 단원 성취도 조회
            for (HistoryItem history : comparisonHistories) {

                Long sessionId =
                        history.getSessionId();

                Map<String, UnitCount> unitMap =
                        getSubjectUnitMap(

                                sessionUnitMap,

                                sessionId,

                                subjectCode
                        );

                UnitCount count =
                        unitMap.get(unitName);


                // 해당 시험에서 출제되지 않은 단원
                if (count == null) {

                    scores.add(

                            UnitScore.builder()

                                    .sessionId(sessionId)

                                    .included(false)

                                    .totalQuestionCount(0)

                                    .correctCount(0)

                                    .correctRate(null)

                                    .build()
                    );

                    continue;
                }


                // 실제 출제된 단원
                scores.add(

                        UnitScore.builder()

                                .sessionId(sessionId)

                                .included(true)

                                .totalQuestionCount(
                                        count.totalQuestionCount
                                )

                                .correctCount(
                                        count.correctCount
                                )

                                .correctRate(
                                        calculateRate(

                                                count.correctCount,

                                                count.totalQuestionCount
                                        )
                                )

                                .build()
                );
            }


            // 9-3. 최초 비교 시험 단원 정답률
            BigDecimal previousRate =
                    scores.size() < MIN_COMPARE_COUNT

                    ? null

                    : scores.get(0).getCorrectRate();


            // 9-4. 기준 시험 단원 정답률
            BigDecimal currentRate =
                    scores.isEmpty()

                    ? null

                    : scores.get(
                            scores.size() - 1
                    ).getCorrectRate();


            // 9-5. 단원별 변화 계산
            BigDecimal change =
                    calculateChange(
                            previousRate,
                            currentRate
                    );


            unitTrends.add(

                    UnitTrend.builder()

                            .unitName(unitName)

                            .scores(scores)

                            .previousRate(previousRate)

                            .currentRate(currentRate)

                            .change(change)

                            .build()
            );
        }

        return unitTrends;
    }


    // ========================================
    // 10. 반복 취약 단원 추출
    // ========================================

    private List<WeakUnit> buildPersistentWeakUnits(

            String subjectCode,

            String subjectName,

            List<UnitTrend> unitTrends

    ) {

        List<WeakUnit> weakUnits =
                new ArrayList<>();


        for (UnitTrend trend : unitTrends) {

            int appearedCount = 0;

            int weakCount = 0;


            // 10-1. 실제 출제 및 취약 횟수 집계
            for (UnitScore score : trend.getScores()) {

                if (!Boolean.TRUE.equals(
                        score.getIncluded()
                )) {

                    continue;
                }

                appearedCount++;

                if (score.getCorrectRate() != null

                        && score.getCorrectRate()
                                .compareTo(WEAK_RATE) < 0) {

                    weakCount++;
                }
            }


            // 10-2. 두 번 이상 출제된 단원만 판단
            if (appearedCount < MIN_COMPARE_COUNT) {

                continue;
            }


            // 10-3. 모든 출제 시험에서 50% 미만인지 확인
            if (weakCount != appearedCount) {

                continue;
            }


            // 10-4. 기준 시험에서도 취약해야 함
            if (trend.getCurrentRate() == null

                    || trend.getCurrentRate()
                            .compareTo(WEAK_RATE) >= 0) {

                continue;
            }


            String message =
                    trend.getUnitName()

                    + " 단원은 출제된 "

                    + appearedCount

                    + "번의 시험에서 모두 정답률이 50% 미만입니다. "

                    + "미응답 여부와 출제 문항 수를 함께 확인하고 "

                    + "필요한 개념을 복습해 보세요.";


            weakUnits.add(

                    WeakUnit.builder()

                            .subjectCode(subjectCode)

                            .subjectName(subjectName)

                            .unitName(trend.getUnitName())

                            .appearedCount(appearedCount)

                            .weakCount(weakCount)

                            .latestRate(
                                    trend.getCurrentRate()
                            )

                            .message(message)

                            .build()
            );
        }


        // 낮은 정답률 우선 정렬
        weakUnits.sort((a, b) -> {

            int rateCompare =
                    a.getLatestRate()
                            .compareTo(
                                    b.getLatestRate()
                            );

            if (rateCompare != 0) {

                return rateCompare;
            }

            return Integer.compare(

                    b.getWeakCount(),

                    a.getWeakCount()
            );
        });

        return weakUnits;
    }


    // ========================================
    // 11. 시험별 과목 단원 Map 조회
    // ========================================

    private Map<String, UnitCount> getSubjectUnitMap(

            Map<Long, Map<String, Map<String, UnitCount>>>
                    sessionUnitMap,

            Long sessionId,

            String subjectCode

    ) {

        Map<String, Map<String, UnitCount>> subjectMap =
                sessionUnitMap.get(sessionId);

        if (subjectMap == null) {

            return Collections.emptyMap();
        }

        return subjectMap.getOrDefault(

                subjectCode,

                Collections.emptyMap()
        );
    }


    // ========================================
    // 12. 정답률 계산
    // ========================================

    private BigDecimal calculateRate(

            int correctCount,

            int totalQuestionCount

    ) {

        if (totalQuestionCount <= 0) {

            return null;
        }

        return BigDecimal.valueOf(correctCount)

                .multiply(BigDecimal.valueOf(100))

                .divide(

                        BigDecimal.valueOf(
                                totalQuestionCount
                        ),

                        2,

                        RoundingMode.HALF_UP
                );
    }


    // ========================================
    // 13. 정답률 증감 계산
    // ========================================

    private BigDecimal calculateChange(

            BigDecimal previousRate,

            BigDecimal currentRate

    ) {

        // 출제되지 않은 단원은 변화 계산 제외
        if (previousRate == null
                || currentRate == null) {

            return null;
        }

        return currentRate

                .subtract(previousRate)

                .setScale(
                        2,
                        RoundingMode.HALF_UP
                );
    }


    // ========================================
    // 14. 내부 단원별 집계 Class
    // ========================================

    private static class UnitCount {

        private int totalQuestionCount = 0;

        private int correctCount = 0;
    }
}
