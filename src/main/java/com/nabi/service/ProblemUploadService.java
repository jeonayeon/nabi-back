package com.nabi.service;

import com.nabi.dto.ProblemUploadRequestDto;
import com.nabi.dto.ProblemUploadResponseDto;

public interface ProblemUploadService {

    // 문제 업로드 및 인식 작업 생성
    ProblemUploadResponseDto uploadProblem(
            Long memberId,
            ProblemUploadRequestDto request);

}