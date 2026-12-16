package com.nabi.repository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.PlanSuggestion;

public interface PlanSuggestionRepository extends JpaRepository<PlanSuggestion, Long> {
	List<PlanSuggestion> findBySubjectPlan_SubjectPlanIdInOrderBySuggestIdAsc(Collection<Long> subjectPlanIds);

    // 동일 레벨테스트 학습 제안 중복 등록 확인
    boolean existsBySubjectPlan_SubjectPlanIdAndLevelTestSessionIdAndLevelTestRecommendationNo(
            Long subjectPlanId,
            Long levelTestSessionId,
            Integer levelTestRecommendationNo
    );

    // 등록된 원본 레벨테스트 학습 제안 조회
    Optional<PlanSuggestion>
        findBySubjectPlan_SubjectPlanIdAndLevelTestSessionIdAndLevelTestRecommendationNo(
            Long subjectPlanId,
            Long levelTestSessionId,
            Integer levelTestRecommendationNo
    );

    // 과목별 레벨테스트 학습 제안 조회
    List<PlanSuggestion>
        findBySubjectPlan_SubjectPlanIdAndOriginTypeOrderByCreatedAtDesc(
            Long subjectPlanId,
            String originType
    );
}