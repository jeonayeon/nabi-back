package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.MembershipHistory;

public interface MembershipHistoryRepository extends JpaRepository<MembershipHistory, Long> {

}
