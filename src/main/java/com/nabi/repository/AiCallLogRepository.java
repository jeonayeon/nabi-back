package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.AiCallLog;

public interface AiCallLogRepository extends JpaRepository<AiCallLog, Long> {

}
