package com.nabi.dto.leveltest;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LevelTestTimerResponseDto {

    private Boolean success;

    private Long sessionId;

    private String status;

    // 전체 제한 시간(분)
    private Integer timeLimitMinutes;

    // 실제 남은 시간(초)
    private Integer remainingSeconds;

    // 타이머 작동 여부
    private Boolean timerRunning;

    // 시간 초과 여부
    private Boolean expired;

    // 타이머 시작 시각
    private LocalDateTime timerStartedAt;

    // 시험 종료 예정 시각
    private LocalDateTime expiresAt;

    // 서버 기준 현재 시각
    private LocalDateTime serverTime;

    private String message;
}