package com.nabi.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Study;

public interface StudyRepository extends JpaRepository<Study, Long> {
	// StudyRepository
	List<Study> findByPlan_PlanIdAndIsActiveTrueAndStudyDateBetweenOrderByStudyDateAscStudyIdAsc(
			Long planId, LocalDate start, LocalDate end);

	// 이 제안으로 만든 할 일이 플랜에 남아 있는지
	boolean existsBySourceSuggest_SuggestIdAndIsActiveTrue(Long suggestId);

	// 이 제안으로 만들었다가 뺀 할 일 중 가장 최근 것
	Optional<Study> findFirstBySourceSuggest_SuggestIdAndIsActiveFalseOrderByStudyIdDesc(Long suggestId);
}
