package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.entity.JokboAnswer;
import com.nabi.entity.Subject;

public interface JokboAnswerRepository extends JpaRepository<JokboAnswer, Long> {
	// 족보의 학생 답들
	List<JokboAnswer> findByJokbo_JokboId(Long jokboId);
	// 다시 저장할 때 지우기
	void deleteByJokbo_JokboId(Long jokboId);
	
	@Query("select distinct a.mistake from JokboAnswer a where a.jokbo.subjectCode = :subject and a.jokbo.status = 'APPROVED' and a.mistake is not null")
	List<String> findMistakes(@Param("subject") Subject subject);
	
	// 경향 - 내 학교 · 과목의 승인된 족보 학생 답 (문항 · 족보까지 한 번에)
	@Query("select a from JokboAnswer a join fetch a.item i join fetch a.jokbo j where j.school.schoolId = :schoolId and j.subjectCode.subjectCode = :subjectCode and j.status = 'APPROVED'")
	List<JokboAnswer> findTrendAnswers(@Param("schoolId") Long schoolId, @Param("subjectCode") String subjectCode);
}
