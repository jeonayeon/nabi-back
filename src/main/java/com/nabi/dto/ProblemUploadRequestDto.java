package com.nabi.dto;

import java.util.List;

import org.springframework.web.multipart.MultipartFile;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProblemUploadRequestDto {

    private Long studyId;             // 학습 ID

    private String subjectCode;       // 과목 코드

    private String learningType;      // 정시, 수시, 일반 구분

    private String inputType;         // 이미지, PDF, 직접 입력 구분

    private List<MultipartFile> files; // 업로드 파일 목록

    private String problemText;       // 직접 입력한 문제 내용

}