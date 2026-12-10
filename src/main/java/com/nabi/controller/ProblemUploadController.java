
package com.nabi.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.ProblemUploadRequestDto;
import com.nabi.dto.ProblemUploadResponseDto;

import com.nabi.service.ProblemUploadService;

import com.nabi.util.AuthenticatedMemberUtil;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class ProblemUploadController {

    private final ProblemUploadService
            problemUploadService;

    private final AuthenticatedMemberUtil
            authenticatedMemberUtil;


    // ========================================
    // 1. 문제 업로드
    // ========================================

    @PostMapping(
        value = "/upload",
        consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<ProblemUploadResponseDto>
            uploadProblem(

        Authentication authentication,

        @ModelAttribute ProblemUploadRequestDto request

    ) {

        // 1-1. 실제 로그인 회원 ID 조회
        Long memberId =
                authenticatedMemberUtil
                    .getMemberId(authentication);


        // 1-2. 문제 업로드 요청
        ProblemUploadResponseDto response =
                problemUploadService
                    .uploadProblem(
                        memberId,
                        request
                    );


        // 1-3. 업로드 결과 반환
        return new ResponseEntity<>(
            response,
            HttpStatus.CREATED
        );
    }
}
