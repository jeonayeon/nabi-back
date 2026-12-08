package com.nabi.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.MockScore;

public interface MockScoreRepository extends JpaRepository<MockScore, Long> {
	// 같은 시험 중복 확인
	boolean existsByMember_MemberIdAndExamNameAndExamDate(Long memberId, String examName, LocalDate examDate);
	// 정시 시험 목록 불러오기
	List<MockScore> findByMember_MemberIdOrderByExamDateDesc(Long memberId);
}
