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

	// 국어 · 영어 · 수학 영역별 모의고사(수능 포함) 평균 등급 → [영역 이름, 평균] 줄들
	@Query("select a.area, avg(a.grade * 1.0) from MockScoreArea a "
			+ "where a.member.memberId = :memberId and a.grade is not null "
			+ "and a.area in ('국어', '영어', '수학') "
			+ "group by a.area")
	List<Object[]> mockSubjectAvg(@Param("memberId") Long memberId);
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

	// [통계 상세] 추가: 정시 합격자 여러 명의 모의고사 영역 성적 - 영역 평균 · 탐구 선택과목 비교용
	List<MockScoreArea> findByMember_MemberIdIn(java.util.Collection<Long> memberIds);
}
