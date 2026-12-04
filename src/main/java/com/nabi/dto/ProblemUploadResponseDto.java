package com.nabi.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProblemUploadResponseDto {

    private Long submissionId;   // 문제 제출 ID

    private Long jobId;          // OCR 인식 작업 ID

    private String status;      // OCR 인식 상태

    private Integer fileCount;  // 업로드 완료 파일 개수

}