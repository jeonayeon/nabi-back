
package com.nabi.service;

import com.nabi.dto.leveltest.LevelTestOptionsDto;
import com.nabi.dto.leveltest.LevelTestStartRequestDto;
import com.nabi.dto.leveltest.LevelTestStartResponseDto;
import com.nabi.dto.leveltest.LevelTestSolveResponseDto;
import com.nabi.dto.leveltest.LevelTestAnswerRequestDto;
import com.nabi.dto.leveltest.LevelTestAnswerResponseDto;
import com.nabi.dto.leveltest.LevelTestTimerResponseDto;
import com.nabi.dto.leveltest.LevelTestSubmitResponseDto;

public interface LevelTestService {

    // 1. 응시 조건 조회
    LevelTestOptionsDto getOptions();

    // 2. 레벨테스트 시작
    LevelTestStartResponseDto startTest(
            Long memberId,
            LevelTestStartRequestDto request
    );

    // 3. 응시 정보 및 문항 조회
    LevelTestSolveResponseDto getSolve(
            Long memberId,
            Long sessionId
    );

    // 4. 학생 답안 자동 저장
    LevelTestAnswerResponseDto saveAnswer(
            Long memberId,
            Long sessionId,
            Long sessionQuestionId,
            LevelTestAnswerRequestDto request
    );

    // 5. 타이머 시작 및 재시작
    LevelTestTimerResponseDto startTimer(
            Long memberId,
            Long sessionId
    );

    // 6. 타이머 일시정지
    LevelTestTimerResponseDto pauseTimer(
            Long memberId,
            Long sessionId
    );

    // 7. 타이머 상태 조회
    LevelTestTimerResponseDto getTimer(
            Long memberId,
            Long sessionId
    );

    // 8. 레벨테스트 제출 및 자동 채점
    LevelTestSubmitResponseDto submitTest(
            Long memberId,
            Long sessionId
    );

    // 9. 제한 시간 초과 자동 제출
    boolean autoSubmitIfExpired(
            Long memberId,
            Long sessionId
    );
}
