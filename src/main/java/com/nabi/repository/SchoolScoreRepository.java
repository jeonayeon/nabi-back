package com.nabi.repository;


import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.SchoolScore;

public interface SchoolScoreRepository extends JpaRepository<SchoolScore, Long> {
	// 같은 학년, 학기 이미 등록했는지 여부 확인
	boolean existsByMember_MemberIdAndSchoolGradeAndSemester(Long memberId, Integer schoolGrade, Integer semester);
	// 시험 목록 불러오기
	List<SchoolScore> findByMember_MemberIdOrderBySchoolGradeDescSemesterDesc(Long memberId);
	// 수정, 삭제
	Optional<SchoolScore> findByScoreIdAndMember_MemberId(Long socreId, Long memberId);

	List<SchoolScore> findByMember_MemberIdIn(Collection<Long> memberIds);
}