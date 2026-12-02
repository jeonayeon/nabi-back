package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.GradingResult;

public interface GradingResultRepository extends JpaRepository<GradingResult, Long> {

}
