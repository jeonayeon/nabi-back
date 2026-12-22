package com.nabi.repository;

import java.util.List;
import java.util.Optional;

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

	// 과목별 평균 계산용 - 등급 · 학점이 다 있는 내신 과목 성적
	// (과목 코드가 비어 있는 성적이 많아서, 국영수 구분은 서비스에서 과목 이름으로 함)
	@Query("select s from SchoolScoreSubject s "
			+ "where s.member.memberId = :memberId and s.rankGrade is not null and s.credit is not null")
	List<SchoolScoreSubject> findGradedSubjects(@Param("memberId") Long memberId);
	
	// 상세 보기
	List<SchoolScoreSubject> findBySchoolScore_ScoreId(Long scoreId);
	// 수정 삭제
	Optional<SchoolScoreSubject> findBySubjectScoreIdAndMember_MemberId(Long subjectScoreId, Long memberId);
	void deleteBySchoolScore_ScoreId(Long scoreId);
	
	// ========================================
	// 성적 분석용 회원별 전체 내신 과목 성적 조회
	// ========================================
	@Query(
	    "SELECT s " +
	    "FROM SchoolScoreSubject s " +
	    "JOIN FETCH s.schoolScore sc " +
	    "LEFT JOIN FETCH s.subjectCode sub " +

	    "WHERE s.member.memberId = :memberId " +
	    "AND sc.member.memberId = :memberId " +

	    "ORDER BY sc.schoolGrade DESC, " +
	    "sc.semester DESC, " +
	    "s.subjectScoreId ASC"
	)
	List<SchoolScoreSubject> findGradeAnalysisSubjects(
	    @Param("memberId") Long memberId
	);

	// [통계 상세] 추가: 합격자 여러 명의 과목 성적 - 과목군 평균 · 선택과목 비교용
	List<SchoolScoreSubject> findByMember_MemberIdIn(java.util.Collection<Long> memberIds);
}
