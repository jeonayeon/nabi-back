package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.CreditHistory;

public interface CreditHistoryRepository extends JpaRepository<CreditHistory, Long> {

}
