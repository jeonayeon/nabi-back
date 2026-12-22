package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.Question;

public interface QuestionRepository extends JpaRepository<Question, Long> {

	List<Question> findTop3ByReviewStatusOrderByCreatedAtDesc(String status);

	// 대시보드 처리 대기 건수
	long countByReviewStatus(String reviewStatus);
}
