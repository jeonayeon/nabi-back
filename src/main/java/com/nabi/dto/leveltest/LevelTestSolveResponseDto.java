package com.nabi.dto.leveltest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LevelTestSolveResponseDto {

    private Boolean success;

    // 1. 응시 정보
    private Long sessionId;
    private Integer gradeLevel;
    private String gradeName;
    private String goal;
    private String goalName;
    private List<String> subjects;
    private Map<String, String> scopes;
    private String status;

    // 2. 응시 시간 정보
    private Integer timeLimitMinutes;
    private LocalDateTime startedAt;

    // 3. 문항 진행 정보
    private Integer totalQuestionCount;
    private Integer answeredCount;
    private Integer unknownCount;
    private Integer unansweredCount;
    private Integer progressRate;

    // 4. 이어서 풀기 문항 번호
    private Integer resumeQuestionOrder;

    // 5. 실제 출제 문항
    private List<LevelTestQuestionDto> questions;
}