package com.nabi.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.CreditHistory;

public interface CreditHistoryRepository extends JpaRepository<CreditHistory, Long> {

    // 동일 이벤트 처리 여부 확인
    boolean existsByEventKey(String eventKey);

    // 이벤트별 크레딧 이력 조회
    Optional<CreditHistory> findByEventKey(String eventKey);


    boolean existsByCreditBalance_CreditBalanceIdAndType(Long balanceId, String type);
}
