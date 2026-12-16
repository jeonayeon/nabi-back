package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.entity.MockScoreArea;

public interface MockScoreAreaRepository extends JpaRepository<MockScoreArea, Long> {
	// 상세보기
	List<MockScoreArea> findByMock_MockId(Long mockId);
	// 수정 삭제
	Optional<MockScoreArea> findByAreaScoreIdAndMember_MemberId(Long areaScoreId, Long memberId);
	void deleteByMock_MockId(Long mockId);
	
	// ========================================
	// 성적 분석용 회원별 모의고사 영역 성적 조회
	// ========================================
	@Query(
	    "SELECT a " +
	    "FROM MockScoreArea a " +
	    "JOIN FETCH a.mock m " +
	    "LEFT JOIN FETCH a.subjectCode sub " +

	    "WHERE a.member.memberId = :memberId " +
	    "AND m.member.memberId = :memberId " +
	    "AND m.examKind = 'MOCK' " +

	    "ORDER BY m.examDate DESC, " +
	    "m.mockId DESC, " +
	    "a.areaScoreId ASC"
	)
	List<MockScoreArea> findGradeAnalysisAreas(
	    @Param("memberId") Long memberId
	);
}
