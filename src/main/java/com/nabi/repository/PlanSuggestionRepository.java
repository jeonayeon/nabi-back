package com.nabi.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.PlanSuggestion;

public interface PlanSuggestionRepository extends JpaRepository<PlanSuggestion, Long> {
	List<PlanSuggestion> findBySubjectPlan_SubjectPlanIdInOrderBySuggestIdAsc(Collection<Long> subjectPlanIds);

}
