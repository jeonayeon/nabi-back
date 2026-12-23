package com.nabi.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.entity.Question;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    List<Question> findTop3ByReviewStatusOrderByCreatedAtDesc(String status);

    // 대시보드 처리 대기 건수
    long countByReviewStatus(String reviewStatus);

    // 발표용 사전 생성 공용 문제 조회
    @Query(
        "SELECT q FROM Question q " +
        "JOIN FETCH q.subjectCode sub " +
        "WHERE q.sourceType = 'LEVEL_TEST_PRESET' " +
        "AND q.ownerMember IS NULL " +
        "AND q.isActive = true " +
        "AND q.gradeLevel = :gradeLevel " +
        "AND sub.subjectCode = :subjectCode " +
        "AND q.questionType = 'MULTIPLE_CHOICE' " +
        "ORDER BY q.difficulty ASC, q.questionId ASC"
    )
    List<Question> findLevelTestPresetQuestions(
        @Param("gradeLevel") Integer gradeLevel,
        @Param("subjectCode") String subjectCode
    );
}