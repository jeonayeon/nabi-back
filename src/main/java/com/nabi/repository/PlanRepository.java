package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Plan;

public interface PlanRepository extends JpaRepository<Plan, Long> {

}
