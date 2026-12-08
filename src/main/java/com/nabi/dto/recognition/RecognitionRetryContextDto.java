package com.nabi.dto.recognition;

import java.time.LocalDateTime;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecognitionRetryContextDto {

    // 회원 ID
    private Long memberId;

    // 제출 ID
    private Long submissionId;

    // 재검사 대상 문항 ID
    private Long questionId;

    // 원본 파일 ID
    private Long fileId;

    // 원본 파일 저장 키
    private String storageKey;

    // 파일 MIME 타입
    private String mimeType;

    // 과목 코드
    private String subjectCode;

    // 재검사 대상 문항 번호
    private String questionNo;

    // 현재 재검사 횟수
    private Integer retryCount;

    // 재검사 시작 시간
    private LocalDateTime startedAt;

    // 기존 문항 정보
    private Map<String, Object> previousQuestion;

}