package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.PlanSuggestion;

public interface PlanSuggestionRepository extends JpaRepository<PlanSuggestion, Long> {

}
