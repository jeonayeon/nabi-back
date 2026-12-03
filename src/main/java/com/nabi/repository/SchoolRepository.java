package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.School;

public interface SchoolRepository extends JpaRepository<School, Long> {
	List<School> findTop20ByNameContainingOrderByNameAsc(String name); // 맞는 학교 중 앞에서 20개만 가져오기
}
