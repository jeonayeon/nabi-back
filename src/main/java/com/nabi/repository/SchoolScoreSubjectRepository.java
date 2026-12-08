package com.nabi.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.entity.SchoolScoreSubject;

public interface SchoolScoreSubjectRepository extends JpaRepository<SchoolScoreSubject, Long> {
	// 전 학기 전 과목 학점 가중 평균 = Σ(등급×학점) ÷ Σ학점
	// 등급 없는 과목은 제외, *1.0은 정수 나눗셈 방지
	@Query("select sum(s.rankGrade * s.credit) * 1.0 / sum(s.credit) from SchoolScoreSubject s "
			+ "where s.member.memberId = :memberId and s.rankGrade is not null and s.credit is not null")
	Double naesinTotalAvg(@Param("memberId") Long memberId);
}
