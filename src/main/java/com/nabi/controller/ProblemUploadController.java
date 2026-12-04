package com.nabi.controller;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nabi.dto.ProblemUploadRequestDto;
import com.nabi.dto.ProblemUploadResponseDto;
import com.nabi.service.ProblemUploadService;

import lombok.RequiredArgsConstructor;

@Profile("upload-test")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class ProblemUploadController {

    private final ProblemUploadService problemUploadService;

    // 문제 업로드
    @PostMapping(
            value = "/upload",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<ProblemUploadResponseDto> uploadProblem(
            @ModelAttribute ProblemUploadRequestDto request) {

        // 임시 테스트 회원 ID
        Long memberId = 1L;

        ProblemUploadResponseDto response =
                problemUploadService.uploadProblem(memberId, request);

        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    // Postman 테스트용 CSRF 토큰 조회
    @GetMapping("/csrf")
    public CsrfToken csrf(CsrfToken token) {
        return token;
    }
}