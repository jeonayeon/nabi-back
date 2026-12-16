package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nabi.entity.LevelTestSessionQuestion;

public interface LevelTestSessionQuestionRepository
        extends JpaRepository<LevelTestSessionQuestion, Long> {

    // 1. 응시별 출제 문항 전체 조회
    @Query(
        "SELECT sq " +
        "FROM LevelTestSessionQuestion sq " +
        "JOIN FETCH sq.question q " +
        "JOIN FETCH q.subjectCode sub " +
        "WHERE sq.session.sessionId = :sessionId " +
        "AND sq.session.member.memberId = :memberId " +
        "ORDER BY sq.questionOrder ASC"
    )
    List<LevelTestSessionQuestion> findSessionQuestions(
        @Param("sessionId") Long sessionId,
        @Param("memberId") Long memberId
    );


    // 2. 본인 응시 세션의 특정 문항 조회
    Optional<LevelTestSessionQuestion>
        findBySessionQuestionIdAndSession_SessionIdAndSession_Member_MemberId(
            Long sessionQuestionId,
            Long sessionId,
            Long memberId
        );


    // 3. 전체 출제 문항 수 조회
    long countBySession_SessionId(
        Long sessionId
    );
}