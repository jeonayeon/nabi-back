package com.nabi.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import java.time.LocalDate;
import java.time.ZoneId;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.dto.grade.GradeAnalysisDto;
import com.nabi.dto.grade.GradeAnalysisDto.Summary;
import com.nabi.dto.grade.GradeAnalysisDto.Trend;
import com.nabi.dto.grade.GradeAnalysisDto.ExamRow;
import com.nabi.dto.grade.GradeAnalysisDto.SubjectGrade;

import com.nabi.entity.SchoolScore;
import com.nabi.entity.SchoolScoreSubject;
import com.nabi.entity.MockScore;
import com.nabi.entity.MockScoreArea;

import com.nabi.repository.SchoolScoreRepository;
import com.nabi.repository.SchoolScoreSubjectRepository;
import com.nabi.repository.MockScoreRepository;
import com.nabi.repository.MockScoreAreaRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GradeAnalysisServiceImpl
        implements GradeAnalysisService {

    private final SchoolScoreRepository schoolScoreRepository;

    private final SchoolScoreSubjectRepository
        schoolScoreSubjectRepository;

    private final MockScoreRepository mockScoreRepository;

    private final MockScoreAreaRepository mockScoreAreaRepository;


    private static final ZoneId SEOUL =
        ZoneId.of("Asia/Seoul");


    // ========================================
    // 1. 성적 분석 조회
    // ========================================
    @Override
    public GradeAnalysisDto getGradeAnalysis(
            Long memberId,
            String gradeType
    ) {

        // 1-1. 회원 인증 확인
        if (memberId == null) {

            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "로그인이 필요합니다."
            );
        }


        // 1-2. 성적 유형 검증
        String targetType =
            normalizeGradeType(gradeType);


        // 1-3. 성적 유형별 조회
        if ("SCHOOL".equals(targetType)) {

            return getSchoolAnalysis(memberId);
        }

        return getMockAnalysis(memberId);
    }


    // ========================================
    // 2. 내신 성적 분석
    // ========================================
    private GradeAnalysisDto getSchoolAnalysis(
            Long memberId
    ) {

        // 2-1. 전체 학기 성적 조회
        List<SchoolScore> schoolScores =
            schoolScoreRepository
                .findByMember_MemberIdOrderBySchoolGradeDescSemesterDesc(
                    memberId
                );


        // 2-2. 전체 과목 성적 일괄 조회
        List<SchoolScoreSubject> subjects =
            schoolScoreSubjectRepository
                .findGradeAnalysisSubjects(memberId);


        // 2-3. 학기별 과목 성적 그룹화
        Map<Long, List<SchoolScoreSubject>> subjectMap =
            subjects.stream()

                .collect(
                    Collectors.groupingBy(
                        item ->
                            item.getSchoolScore()
                                .getScoreId()
                    )
                );


        // 2-4. 시험별 성적 DTO 생성
        List<ExamRow> examRows =
            new ArrayList<>();


        for (SchoolScore score : schoolScores) {

            List<SchoolScoreSubject> semesterSubjects =
                subjectMap.getOrDefault(
                    score.getScoreId(),
                    Collections.emptyList()
                );


            List<SubjectGrade> subjectGrades =
                semesterSubjects.stream()

                    .map(this::buildSchoolSubject)

                    .collect(Collectors.toList());


            // 학년·학기명 생성
            String examName =
                score.getSchoolGrade()
                    + "학년 "
                    + score.getSemester()
                    + "학기";


            ExamRow examRow = ExamRow.builder()

                .examId(score.getScoreId())

                .examName(examName)

                .schoolGrade(score.getSchoolGrade())

                .semester(score.getSemester())

                .averageGrade(
                    normalizeAverage(
                        score.getAvgGrade()
                    )
                )

                .subjectGrades(subjectGrades)

                .build();


            examRows.add(examRow);
        }


        // 2-5. 학년·학기 내림차순 정렬
        examRows.sort(
            Comparator
                .comparing(
                    ExamRow::getSchoolGrade,
                    Comparator.reverseOrder()
                )

                .thenComparing(
                    ExamRow::getSemester,
                    Comparator.reverseOrder()
                )

                .thenComparing(
                    ExamRow::getExamId,
                    Comparator.reverseOrder()
                )
        );


        // 2-6. 전체 내신 학점 가중 평균
        Double savedTotalAverage =
            schoolScoreSubjectRepository
                .naesinTotalAvg(memberId);


        BigDecimal totalAverage = null;

        if (
            savedTotalAverage != null
            && Double.isFinite(savedTotalAverage)
        ) {

            totalAverage =
                normalizeAverage(
                    BigDecimal.valueOf(
                        savedTotalAverage
                    )
                );
        }


        // 2-7. 최종 응답 생성
        return buildResponse(
            memberId,
            "SCHOOL",
            "내신",
            examRows,
            totalAverage
        );
    }


    // ========================================
    // 3. 내신 과목별 성적 DTO 변환
    // ========================================
    private SubjectGrade buildSchoolSubject(
            SchoolScoreSubject subject
    ) {

        String subjectCode =
            subject.getSubjectCode() == null

                ? null

                : subject.getSubjectCode()
                    .getSubjectCode();


        return SubjectGrade.builder()

            .subjectScoreId(
                subject.getSubjectScoreId()
            )

            .subjectCode(subjectCode)

            .subjectName(subject.getSubject())

            .subjectType(subject.getSubjectType())

            .credit(subject.getCredit())

            .rawScore(subject.getRawScore())

            .subjectAverage(
                subject.getSubjectAvg()
            )

            .grade(
                normalizeGrade(
                    subject.getRankGrade()
                )
            )

            .achievement(
                subject.getAchievement()
            )

            .build();
    }


    // ========================================
    // 4. 모의고사 성적 분석
    // ========================================
    private GradeAnalysisDto getMockAnalysis(
            Long memberId
    ) {

        LocalDate today =
            LocalDate.now(SEOUL);


        // 4-1. 회원별 모의고사 조회
        List<MockScore> mockScores =
            mockScoreRepository

                .findByMember_MemberIdOrderByExamDateDesc(
                    memberId
                )

                .stream()

                // 수능 성적 제외
                .filter(
                    item ->
                        "MOCK".equals(
                            item.getExamKind()
                        )
                )

                // 미래 시험 제외
                .filter(
                    item ->
                        item.getExamDate() != null
                        && !item.getExamDate()
                            .isAfter(today)
                )

                .collect(Collectors.toList());


        // 4-2. 전체 영역별 성적 일괄 조회
        List<MockScoreArea> areas =
            mockScoreAreaRepository
                .findGradeAnalysisAreas(memberId);


        // 4-3. 모의고사별 영역 성적 그룹화
        Map<Long, List<MockScoreArea>> areaMap =
            areas.stream()

                .collect(
                    Collectors.groupingBy(
                        item ->
                            item.getMock()
                                .getMockId()
                    )
                );


        // 4-4. 시험별 성적 DTO 생성
        List<ExamRow> examRows =
            new ArrayList<>();


        for (MockScore score : mockScores) {

            List<MockScoreArea> examAreas =
                areaMap.getOrDefault(
                    score.getMockId(),
                    Collections.emptyList()
                );


            List<SubjectGrade> subjectGrades =
                examAreas.stream()

                    .map(this::buildMockSubject)

                    .collect(Collectors.toList());


            ExamRow examRow = ExamRow.builder()

                .examId(score.getMockId())

                .examName(score.getExamName())

                .schoolGrade(score.getSchoolGrade())

                .examDate(score.getExamDate())

                .examOrg(score.getExamOrg())

                .averageGrade(
                    normalizeAverage(
                        score.getAvgGrade()
                    )
                )

                .subjectGrades(subjectGrades)

                .build();


            examRows.add(examRow);
        }


        // 4-5. 시험 날짜 내림차순 정렬
        examRows.sort(
            Comparator
                .comparing(
                    ExamRow::getExamDate,
                    Comparator.reverseOrder()
                )

                .thenComparing(
                    ExamRow::getExamId,
                    Comparator.reverseOrder()
                )
        );


        // 4-6. 전체 모의고사 평균
        BigDecimal totalAverage =
            calculateMockTotalAverage(examRows);


        // 4-7. 최종 응답 생성
        return buildResponse(
            memberId,
            "MOCK",
            "모의고사",
            examRows,
            totalAverage
        );
    }


    // ========================================
    // 5. 모의고사 영역별 성적 DTO 변환
    // ========================================
    private SubjectGrade buildMockSubject(
            MockScoreArea area
    ) {

        String subjectCode =
            area.getSubjectCode() == null

                ? null

                : area.getSubjectCode()
                    .getSubjectCode();


        BigDecimal rawScore =
            area.getRawScore() == null

                ? null

                : BigDecimal.valueOf(
                    area.getRawScore()
                );


        return SubjectGrade.builder()

            .subjectScoreId(area.getAreaScoreId())

            .subjectCode(subjectCode)

            .subjectName(area.getArea())

            .area(area.getArea())

            .elective(area.getElective())

            .rawScore(rawScore)

            .standardScore(area.getStdScore())

            .percentile(area.getPercentile())

            .grade(
                normalizeGrade(area.getGrade())
            )

            .build();
    }


    // ========================================
    // 6. 공통 응답 생성
    // ========================================
    private GradeAnalysisDto buildResponse(
            Long memberId,
            String gradeType,
            String gradeTypeName,
            List<ExamRow> examRows,
            BigDecimal totalAverage
    ) {

        // 유효한 평균 등급이 존재하는 기록
        List<ExamRow> validRows =
            examRows.stream()

                .filter(
                    row ->
                        row.getAverageGrade() != null
                )

                .collect(Collectors.toList());


        // 최근 성적
        ExamRow latest =
            validRows.isEmpty()

                ? null

                : validRows.get(0);


        // 직전 성적
        ExamRow previous =
            validRows.size() < 2

                ? null

                : validRows.get(1);


        // 요약 통계 생성
        Summary summary =
            buildSummary(
                examRows.size(),
                latest,
                previous,
                totalAverage
            );


        // 그래프 데이터 생성
        List<Trend> trends =
            buildTrends(validRows);


        log.info(
            "성적 분석 조회: memberId={}, gradeType={}, "
                + "examCount={}, validCount={}, totalAverage={}",
            memberId,
            gradeType,
            examRows.size(),
            validRows.size(),
            totalAverage
        );


        return GradeAnalysisDto.builder()

            .success(true)

            .gradeType(gradeType)

            .gradeTypeName(gradeTypeName)

            .summary(summary)

            .trends(trends)

            .examRows(examRows)

            .message("성적 분석을 조회했습니다.")

            .build();
    }


    // ========================================
    // 7. 성적 요약 통계 생성
    // ========================================
    private Summary buildSummary(
            long examCount,
            ExamRow latest,
            ExamRow previous,
            BigDecimal totalAverage
    ) {

        BigDecimal latestAverage =
            latest == null

                ? null

                : latest.getAverageGrade();


        BigDecimal previousAverage =
            previous == null

                ? null

                : previous.getAverageGrade();


        // 등급 변화 = 이전 등급 - 최근 등급
        BigDecimal gradeChange = null;


        if (
            latestAverage != null
            && previousAverage != null
        ) {

            gradeChange =
                previousAverage

                    .subtract(latestAverage)

                    .setScale(
                        2,
                        RoundingMode.HALF_UP
                    );
        }


        return Summary.builder()

            .examCount(examCount)

            .latestExamName(
                latest == null
                    ? null
                    : latest.getExamName()
            )

            .latestAverage(latestAverage)

            .previousExamName(
                previous == null
                    ? null
                    : previous.getExamName()
            )

            .previousAverage(previousAverage)

            .gradeChange(gradeChange)

            .totalAverage(totalAverage)

            // 목표 등급 저장 구조 미확정
            .targetGrade(null)

            .targetGap(null)

            .targetAchieved(null)

            .build();
    }


    // ========================================
    // 8. 성적 추이 그래프 데이터 생성
    // 과거 → 최근 순서
    // ========================================
    private List<Trend> buildTrends(
            List<ExamRow> validRows
    ) {

        List<ExamRow> orderedRows =
            new ArrayList<>(validRows);


        // 기존 최신순 목록을 과거순으로 변경
        Collections.reverse(orderedRows);


        return orderedRows.stream()

            .map(row ->

                Trend.builder()

                    .examId(row.getExamId())

                    .examName(row.getExamName())

                    .schoolGrade(
                        row.getSchoolGrade()
                    )

                    .semester(row.getSemester())

                    .examDate(row.getExamDate())

                    .averageGrade(
                        row.getAverageGrade()
                    )

                    .build()
            )

            .collect(Collectors.toList());
    }


    // ========================================
    // 9. 전체 모의고사 평균 계산
    // 기존 시험별 평균 등급의 산술 평균
    // ========================================
    private BigDecimal calculateMockTotalAverage(
            List<ExamRow> examRows
    ) {

        BigDecimal sum =
            BigDecimal.ZERO;

        long count = 0;


        for (ExamRow row : examRows) {

            BigDecimal average =
                row.getAverageGrade();


            if (average == null) {

                continue;
            }


            sum = sum.add(average);

            count++;
        }


        if (count == 0) {

            return null;
        }


        return sum.divide(

            BigDecimal.valueOf(count),

            2,

            RoundingMode.HALF_UP
        );
    }


    // ========================================
    // 10. 평균 등급 데이터 검증
    // ========================================
    private BigDecimal normalizeAverage(
            BigDecimal value
    ) {

        if (value == null) {

            return null;
        }


        if (
            value.compareTo(BigDecimal.ONE) < 0
            || value.compareTo(
                BigDecimal.valueOf(9)
            ) > 0
        ) {

            return null;
        }


        return value.setScale(
            2,
            RoundingMode.HALF_UP
        );
    }


    // ========================================
    // 11. 과목별 등급 데이터 검증
    // ========================================
    private Integer normalizeGrade(
            Integer value
    ) {

        if (
            value == null
            || value < 1
            || value > 9
        ) {

            return null;
        }

        return value;
    }


    // ========================================
    // 12. 성적 유형 정규화 및 검증
    // ========================================
    private String normalizeGradeType(
            String gradeType
    ) {

        String type =
            gradeType == null
                || gradeType.isBlank()

                ? "SCHOOL"

                : gradeType.trim()
                    .toUpperCase(Locale.ROOT);


        if (
            !"SCHOOL".equals(type)
            && !"MOCK".equals(type)
        ) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "지원하지 않는 성적 유형입니다."
            );
        }

        return type;
    }
}