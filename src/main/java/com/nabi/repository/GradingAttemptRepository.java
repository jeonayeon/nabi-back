package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.GradingAttempt;

public interface GradingAttemptRepository extends JpaRepository<GradingAttempt, Long> {

}
