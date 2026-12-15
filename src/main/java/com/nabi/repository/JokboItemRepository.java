package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.entity.JokboItem;
import com.nabi.entity.Subject;

public interface JokboItemRepository extends JpaRepository<JokboItem, Long> {
	// 족보의 문항들 - 번호 순서
	List<JokboItem> findByJokbo_JokboIdOrderByItemIdAsc(Long jokboId);
	// 작성 중 취소할 때 문항 지우기
	void deleteByJokbo_JokboId(Long jokboId);
	
	@Query("select distinct i.unitName from JokboItem i where i.jokbo.subjectCode = :subject and i.jokbo.status = 'APPROVED' and i.unitName is not null")
	List<String> findUnitNames(@Param("subject") Subject subject);

	@Query("select distinct i.itemKind from JokboItem i where i.jokbo.subjectCode = :subject and i.jokbo.status = 'APPROVED' and i.itemKind is not null")
	List<String> findItemKinds(@Param("subject") Subject subject);

	@Query("select distinct i.essayTopic from JokboItem i where i.jokbo.subjectCode = :subject and i.jokbo.status = 'APPROVED' and i.essayTopic is not null")
	List<String> findEssayTopics(@Param("subject") Subject subject);
	
	// 경향 - 내 학교 · 과목의 승인된 족보 문항 (족보 정보까지 한 번에)
	@Query("select i from JokboItem i join fetch i.jokbo j where j.school.schoolId = :schoolId and j.subjectCode.subjectCode = :subjectCode and j.status = 'APPROVED'")
	List<JokboItem> findTrendItems(@Param("schoolId") Long schoolId, @Param("subjectCode") String subjectCode);
	
	// 정답이 하나라도 저장되어 있는지
	boolean existsByJokbo_JokboIdAndAnswerIsNotNull(Long jokboId);
}
