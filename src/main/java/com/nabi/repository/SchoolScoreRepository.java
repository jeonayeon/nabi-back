package com.nabi.repository;


import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.SchoolScore;

public interface SchoolScoreRepository extends JpaRepository<SchoolScore, Long> {
	// 같은 학년, 학기 이미 등록했는지 여부 확인
	boolean existsByMember_MemberIdAndSchoolGradeAndSemester(Long memberId, Integer schoolGrade, Integer semester);
}