package com.nabi.repository.admin;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.nabi.dto.AiUsageDto;
import com.nabi.entity.AiCallLog;





public interface AdminAiUsageRepository extends JpaRepository<AiCallLog, Long> {

    @Query("SELECT new com.nabi.dto.AiUsageDto(" +
           "c.aiFn.featureCode, c.aiFn.name, " +
           "COUNT(c), " +
           "SUM(CASE WHEN c.status = 'ERROR' THEN 1L ELSE 0L END), " +
           "SUM(c.inputTokens), SUM(c.outputTokens), SUM(c.cost)) " +
           "FROM AiCallLog c " +
           "GROUP BY c.aiFn.featureCode, c.aiFn.name")
    List<AiUsageDto> findUsageSummary();
}