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
public class RecognitionStatusDto {

    // 문제 제출 ID
    private Long submissionId;

    // 제출 학습 유형 및 연결된 학습 ID (미완료 작업 이어하기)
    private String learningType;
    private Long studyId;

    // 인식 작업 ID
    private Long jobId;

    // 인식 작업 상태
    private String status;

    // 전체 인식 문항 수 (GROUP 제외)
    private Integer questionCount;

    // 확인 필요 문항 수
    private Integer reviewCount;

    // 인식 실패 사유
    private String errorMessage;

    // 인식 작업 생성 시간
    private LocalDateTime createdAt;

    // 인식 작업 완료 시간
    private LocalDateTime finishedAt;

}
