package com.nabi.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nabi.entity.LevelTestAnswer;

public interface LevelTestAnswerRepository
        extends JpaRepository<LevelTestAnswer, Long> {

    // 1. 특정 문항의 기존 답안 조회
    Optional<LevelTestAnswer>
        findBySessionQuestion_SessionQuestionId(
            Long sessionQuestionId
        );


    // 2. 응시 세션의 전체 답안 조회
    List<LevelTestAnswer>
        findBySessionQuestion_Session_SessionId(
            Long sessionId
        );


    // 3. 저장된 답안 수 조회
    long countBySessionQuestion_Session_SessionId(
        Long sessionId
    );
}