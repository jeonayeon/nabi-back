package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.MockScore;

public interface MockScoreRepository extends JpaRepository<MockScore, Long> {

}
