package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.RefundRequest;

public interface RefundRequestRepository extends JpaRepository<RefundRequest, Long> {

}
