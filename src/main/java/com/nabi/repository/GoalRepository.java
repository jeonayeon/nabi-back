package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Goal;

public interface GoalRepository extends JpaRepository<Goal, Long> {

}
