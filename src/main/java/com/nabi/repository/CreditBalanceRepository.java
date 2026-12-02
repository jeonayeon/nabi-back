package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.CreditBalance;

public interface CreditBalanceRepository extends JpaRepository<CreditBalance, Long> {

}
