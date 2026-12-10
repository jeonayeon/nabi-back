
package com.nabi.dto.recognition;

import java.util.List;

import com.nabi.dto.SubmittedQuestionDto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecognitionResultDto {

    // 문제 제출 ID
    private Long submissionId;

    // 인식 작업 ID
    private Long jobId;

    // 인식 상태
    private String status;

    // 선택 과목
    private String subjectCode;

    // 입력 유형
    private String inputType;

    // 직접 입력한 문제 및 학생 답안 원본 (신규)
    private String originalText;

    // 학습 유형
    private String learningType;

    // 연결 학습 ID
    private Long studyId;

    // 전체 문항 수
    private Integer questionCount;

    // 확인 필요 문항 수
    private Integer reviewCount;

    // 인식 결과 문항 목록
    private List<SubmittedQuestionDto> questions;

}
