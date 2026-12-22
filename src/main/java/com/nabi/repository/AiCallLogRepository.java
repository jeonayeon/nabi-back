package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.nabi.entity.AiCallLog;



public interface AiCallLogRepository extends JpaRepository<AiCallLog, Long> {

	
	@Query("SELECT sum(a.cost) FROM AiCallLog a")
	Long sumCost();
	
	@Query("SELECT a.aiFn.featureCode, COUNT(a) FROM AiCallLog a GROUP BY a.aiFn.featureCode")
	List<Object[]> countByFeature();
	
	@Query("SELECT FUNCTION('DATE', a.createdAt), COUNT(a) FROM AiCallLog a GROUP BY FUNCTION('DATE', a.createdAt) ORDER BY FUNCTION('DATE', a.createdAt)")
	List<Object[]> countByDay();
	
	List<AiCallLog> findTop3ByStatusOrderByCreatedAtDesc(String status);

	// 대시보드 처리 대기 건수
	long countByStatus(String status);
}
