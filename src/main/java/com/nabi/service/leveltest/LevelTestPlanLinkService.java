package com.nabi.service.leveltest;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Comparator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nabi.entity.LevelTestSession;
import com.nabi.entity.Plan;
import com.nabi.entity.PlanSuggestion;
import com.nabi.entity.SubjectPlan;
import com.nabi.repository.LevelTestSessionRepository;
import com.nabi.repository.PlanRepository;
import com.nabi.repository.PlanSuggestionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class LevelTestPlanLinkService {

    private final LevelTestSessionRepository sessionRepository;
    private final PlanRepository planRepository;
    private final PlanSuggestionRepository planSuggestionRepository;
    private final ObjectMapper objectMapper;

    private static final String ORIGIN_TYPE = "LEVEL_TEST";

    // 임시 기본 추천 시간
    private static final int DEFAULT_MINUTES = 30;

    /**
     * 기존 활성 플랜에 레벨테스트 학습 제안 등록
     * 실제 캘린더에는 등록하지 않는다.
     */
    @Transactional
    public int linkToActivePlan(Long memberId, Long sessionId) {

        // 1. 본인의 레벨테스트 세션 조회 및 잠금
        LevelTestSession session = sessionRepository
                .findSessionForUpdate(sessionId, memberId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "레벨테스트 세션을 찾을 수 없습니다."));

        // 2. AI 분석이 완료된 세션만 연동
        if (!"COMPLETED".equals(session.getStatus())
                || session.getAnalysis() == null
                || session.getCompletedAt() == null) {
            return 0;
        }

        // 3. 레벨테스트 학습 목표 확인
        JsonNode scope = readJson(session.getScopeJson());

        String goal = scope.path("goal").asText("");

        // 목표 미정인 경우 원본 분석에 보존
        if (!"NAESIN".equals(goal)
                && !"JEONGSI".equals(goal)) {
            return 0;
        }

        // 4. 회원의 해당 유형 활성 플랜 조회
        Plan plan = planRepository
                .selectActivePlan(memberId, goal)
                .orElse(null);

        // 플랜이 없으면 기존 analysis에 보존
        if (plan == null) {
            log.info("레벨테스트 플랜 반영 대기: sessionId={}",
                    sessionId);
            return 0;
        }

        // 종료일이 지난 플랜에는 등록하지 않음
        if (plan.getEndDate().isBefore(LocalDate.now())) {
            return 0;
        }

        // 5. AI 학습 제안 조회
        JsonNode analysis = readJson(session.getAnalysis());
        JsonNode recommendations = analysis.path("recommendations");

        if (!recommendations.isArray()
                || recommendations.size() == 0) {
            return 0;
        }

        int savedCount = 0;

        // 6. 추천 학습 항목별 처리
        for (int i = 0; i < recommendations.size(); i++) {

            JsonNode recommendation = recommendations.get(i);

            int recommendationNo = i + 1;

            String subjectCode = recommendation
                    .path("subjectCode").asText("").trim();

            String unitName = recommendation
                    .path("unitName").asText("").trim();

            String reason = recommendation
                    .path("reason").asText("").trim();

            String studyMethod = recommendation
                    .path("studyMethod").asText("").trim();

            // 필수 추천 정보 확인
            if (unitName.isEmpty()
                    || reason.isEmpty()
                    || studyMethod.isEmpty()) {
                continue;
            }

            // 7. 해당 과목의 SubjectPlan 조회
            SubjectPlan subjectPlan =
                    resolveSubjectPlan(plan, subjectCode);

            // 플랜에 포함되지 않은 과목은 제외
            if (subjectPlan == null) {
                continue;
            }

            // 8. 동일 원본 학습 제안 중복 등록 방지
            boolean exists = planSuggestionRepository
                    .existsBySubjectPlan_SubjectPlanIdAndLevelTestSessionIdAndLevelTestRecommendationNo(
                            subjectPlan.getSubjectPlanId(),
                            sessionId,
                            recommendationNo
                    );

            if (exists) {
                continue;
            }

            // 9. 기존 학습 제안 형식으로 변환
            String title = unitName + " 개념 + 점검";

            if (title.length() > 300) {
                title = title.substring(0, 300);
            }

            String steps = writeJson(List.of(
                    Map.of(
                            "title", "추천 학습 진행",
                            "desc", studyMethod
                    )
            ));

            // 10. 학습 제안 목록에 저장
            PlanSuggestion suggestion = PlanSuggestion.builder()
                    .subjectPlan(subjectPlan)
                    .originType(ORIGIN_TYPE)
                    .levelTestSessionId(sessionId)
                    .levelTestRecommendationNo(recommendationNo)
                    .title(title)
                    .reason(reason)
                    .estMinutes(DEFAULT_MINUTES)
                    .steps(steps)
                    .status("OFFERED")
                    .build();

            planSuggestionRepository.save(suggestion);

            savedCount++;
        }

        log.info(
                "레벨테스트 학습 제안 연동 완료: sessionId={}, planId={}, count={}",
                sessionId,
                plan.getPlanId(),
                savedCount
        );

        return savedCount;
    }

    /**
     * 플랜에 포함된 과목별 SubjectPlan 반환
     */
    private SubjectPlan resolveSubjectPlan(
            Plan plan, String subjectCode) {

        switch (subjectCode) {
            case "KOR":
                return plan.getKorSubjectPlan();

            case "ENG":
                return plan.getEngSubjectPlan();

            case "MATH":
                return plan.getMathSubjectPlan();

            default:
                return null;
        }
    }

    /**
     * JSON 문자열 읽기
     */
    private JsonNode readJson(String value) {

        try {
            return objectMapper.readTree(value);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "레벨테스트 JSON 데이터 읽기 실패", e);
        }
    }

    /**
     * 객체를 JSON 문자열로 변환
     */
    private String writeJson(Object value) {

        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "학습 제안 JSON 변환 실패", e);
        }
    }
    
    /**
     * 기존 활성 플랜에 저장된 레벨테스트 학습 제안 조회
     * 내신·정시 공통
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getPlanSuggestions(
            Long memberId,
            String planType
    ) {

        if (!"NAESIN".equals(planType)
                && !"JEONGSI".equals(planType)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "올바르지 않은 플랜 유형입니다."
            );
        }

        Plan plan = planRepository
                .selectActivePlan(memberId, planType)
                .orElse(null);

        List<Map<String, Object>> suggestions =
                new ArrayList<>();

        Map<String, Object> result =
                new LinkedHashMap<>();

        result.put("success", true);
        result.put("planType", planType);

        // 활성 플랜이 없는 경우
        if (plan == null
                || plan.getEndDate().isBefore(LocalDate.now())) {

            result.put("hasActivePlan", false);
            result.put("planId", null);
            result.put("offeredCount", 0);
            result.put("addedCount", 0);
            result.put("suggestions", suggestions);

            return result;
        }

        // 플랜에 포함된 과목만 조회
        for (String subjectCode :
                List.of("KOR", "ENG", "MATH")) {

            SubjectPlan subjectPlan =
                    resolveSubjectPlan(plan, subjectCode);

            if (subjectPlan == null) {
                continue;
            }

            List<PlanSuggestion> rows =
                    planSuggestionRepository
                        .findBySubjectPlan_SubjectPlanIdAndOriginTypeOrderByCreatedAtDesc(
                            subjectPlan.getSubjectPlanId(),
                            ORIGIN_TYPE
                        );

            for (PlanSuggestion ps : rows) {

                // 표시 대상 상태만 조회
                if (!"OFFERED".equals(ps.getStatus())
                        && !"ADDED".equals(ps.getStatus())) {
                    continue;
                }

                Map<String, Object> item =
                        new LinkedHashMap<>();

                item.put("suggestId", ps.getSuggestId());
                item.put("subjectPlanId",
                        subjectPlan.getSubjectPlanId());

                item.put("subjectCode", subjectCode);
                item.put("originType", ps.getOriginType());
                item.put("originName", "레벨테스트");

                item.put("levelTestSessionId",
                        ps.getLevelTestSessionId());

                item.put("levelTestRecommendationNo",
                        ps.getLevelTestRecommendationNo());

                item.put("title", ps.getTitle());
                item.put("reason", ps.getReason());
                item.put("estMinutes", ps.getEstMinutes());
                item.put("steps", readJson(ps.getSteps()));

                item.put("status", ps.getStatus());
                item.put("startDate", ps.getStartDate());
                item.put("endDate", ps.getEndDate());
                item.put("createdAt", ps.getCreatedAt());

                suggestions.add(item);
            }
        }

        long offeredCount = suggestions.stream()
                .filter(s -> "OFFERED".equals(s.get("status")))
                .count();

        long addedCount = suggestions.stream()
                .filter(s -> "ADDED".equals(s.get("status")))
                .count();

        result.put("hasActivePlan", true);
        result.put("planId", plan.getPlanId());
        result.put("planName", plan.getName());
        result.put("planStartDate", plan.getStartDate());
        result.put("planEndDate", plan.getEndDate());
        result.put("offeredCount", offeredCount);
        result.put("addedCount", addedCount);
        result.put("suggestions", suggestions);

        return result;
    }
    
    /**
     * 신규 플랜 생성에 활용할 레벨테스트 학습 제안 조회
     * 과목별 가장 최근에 응시한 완료 세션을 사용한다.
     * 기존 플랜 존재 여부와 관계없이 조회 가능하다.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getAvailableRecommendations(
            Long memberId,
            String planType
    ) {

        // 1. 플랜 유형 검증
        if (!"NAESIN".equals(planType)
                && !"JEONGSI".equals(planType)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "올바르지 않은 플랜 유형입니다."
            );
        }

        // 2. 회원별 레벨테스트 응시 내역 조회
        List<LevelTestSession> sessions =
                sessionRepository
                    .findByMember_MemberIdOrderByStartedAtDescSessionIdDesc(
                        memberId
                    );

        List<Map<String, Object>> recommendations =
                new ArrayList<>();

        // 이미 최신 결과를 확보한 과목
        Set<String> processedSubjects = new HashSet<>();

        // 반영 대상 과목
        Set<String> supportedSubjects =
                Set.of("KOR", "ENG", "MATH");

        // 3. 최근 응시 세션부터 확인
        for (LevelTestSession session : sessions) {

            // 분석이 완료된 세션만 사용
            if (!"COMPLETED".equals(session.getStatus())
                    || session.getCompletedAt() == null
                    || session.getAnalysis() == null
                    || session.getScopeJson() == null
                    || session.getSubjectsJson() == null) {
                continue;
            }

            // 4. 학습 목표 확인
            JsonNode scope = readJson(session.getScopeJson());

            String goal = scope.path("goal").asText("");

            // 내신·정시 목표가 같은 결과만 사용
            if (!planType.equals(goal)) {
                continue;
            }

            // 5. 해당 세션의 응시 과목 확인
            JsonNode subjects =
                    readJson(session.getSubjectsJson());

            if (!subjects.isArray()) {
                continue;
            }

            Set<String> targetSubjects = new HashSet<>();

            for (JsonNode subject : subjects) {

                String subjectCode = subject.asText("");

                if (supportedSubjects.contains(subjectCode)
                        && !processedSubjects.contains(subjectCode)) {

                    targetSubjects.add(subjectCode);
                }
            }

            // 이미 최신 결과를 확보한 과목만 있으면 제외
            if (targetSubjects.isEmpty()) {
                continue;
            }

            // 6. 분석 결과에서 AI 학습 제안 추출
            JsonNode analysis =
                    readJson(session.getAnalysis());

            JsonNode rows =
                    analysis.path("recommendations");

            if (!rows.isArray()) {
                continue;
            }

            for (int i = 0; i < rows.size(); i++) {

                JsonNode row = rows.get(i);

                String subjectCode =
                        row.path("subjectCode").asText("");

                if (!targetSubjects.contains(subjectCode)) {
                    continue;
                }

                String unitName =
                        row.path("unitName").asText("").trim();

                String reason =
                        row.path("reason").asText("").trim();

                String studyMethod =
                        row.path("studyMethod").asText("").trim();

                if (unitName.isEmpty()
                        || reason.isEmpty()
                        || studyMethod.isEmpty()) {
                    continue;
                }

                String title = unitName + " 개념 + 점검";

                if (title.length() > 300) {
                    title = title.substring(0, 300);
                }

                Map<String, Object> item =
                        new LinkedHashMap<>();

                item.put("levelTestSessionId",
                        session.getSessionId());

                item.put("levelTestRecommendationNo", i + 1);

                item.put("priority",
                        row.path("priority").asInt(i + 1));

                item.put("subjectCode", subjectCode);

                item.put("subjectName",
                        row.path("subjectName").asText(""));

                item.put("gradeLevel",
                        session.getGradeLevel());

                item.put("scope",
                        scope.path("scopes")
                             .path(subjectCode)
                             .asText(""));

                item.put("unitName", unitName);
                item.put("title", title);
                item.put("reason", reason);
                item.put("studyMethod", studyMethod);
                item.put("estMinutes", DEFAULT_MINUTES);

                item.put("originType", ORIGIN_TYPE);
                item.put("originName", "레벨테스트");

                item.put("completedAt",
                        session.getCompletedAt());

                item.put("steps", List.of(
                        Map.of(
                                "title", "추천 학습 진행",
                                "desc", studyMethod
                        )
                ));

                recommendations.add(item);
            }

            // 최신 완료 결과를 사용한 과목은
            // 과거 레벨테스트 결과에서 다시 가져오지 않는다.
            processedSubjects.addAll(targetSubjects);

            // 국·영·수 최신 결과를 모두 확인한 경우 종료
            if (processedSubjects.containsAll(supportedSubjects)) {
                break;
            }
        }

        // 7. 과목별 AI 추천 우선순위 정렬
        recommendations.sort(
                Comparator
                    .comparing((Map<String, Object> item) ->
                            (String) item.get("subjectCode"))
                    .thenComparingInt(item ->
                            (Integer) item.get("priority"))
                    .thenComparingInt(item ->
                            (Integer) item.get(
                                    "levelTestRecommendationNo"))
        );

        // 8. 응답 구성
        Map<String, Object> result =
                new LinkedHashMap<>();

        result.put("success", true);
        result.put("planType", planType);

        result.put("hasRecommendations",
                !recommendations.isEmpty());

        result.put("recommendationCount",
                recommendations.size());

        result.put("recommendations", recommendations);

        return result;
    }
}