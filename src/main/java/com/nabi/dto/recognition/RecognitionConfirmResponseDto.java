package com.nabi.dto.recognition;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecognitionConfirmResponseDto {

    // 제출 ID
    private Long submissionId;

    // 최종 확인 성공 여부
    private Boolean success;

    // 제출 상태
    private String status;

    // 전체 실제 문항 수
    private Integer questionCount;

    // 최종 확인 문항 수
    private Integer confirmedQuestionCount;

    // 답안 미작성 문항 수
    private Integer blankAnswerCount;

    // 채점 진행 가능 여부
    private Boolean canGrade;

    // 최종 확인 시간
    private LocalDateTime confirmedAt;

    // 처리 결과 메시지
    private String message;

}