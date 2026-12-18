
package com.nabi.controller;

import org.springframework.core.io.Resource;

import org.springframework.http.ResponseEntity;

import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;

import com.nabi.service.RecognitionTransactionService;
import com.nabi.dto.RecognitionJobDto;

import com.nabi.dto.recognition.RecognitionStatusDto;
import com.nabi.dto.recognition.RecognitionResultDto;

import com.nabi.service.RecognitionQueryService;

import com.nabi.util.AuthenticatedMemberUtil;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/problems")
public class RecognitionQueryController {

    private final RecognitionQueryService
            recognitionQueryService;

    private final AuthenticatedMemberUtil
            authenticatedMemberUtil;
    
    private final RecognitionTransactionService
    		recognitionTransactionService;


    // ========================================
    // 1. 인식 작업 상태 조회
    // ========================================

    @GetMapping("/{submissionId}/recognition/status")
    public ResponseEntity<RecognitionStatusDto>
            getRecognitionStatus(

        Authentication authentication,

        @PathVariable Long submissionId

    ) {

        // 1-1. 실제 로그인 회원 ID 조회
        Long memberId =
                authenticatedMemberUtil
                    .getMemberId(authentication);


        // 1-2. 인식 작업 상태 조회
        RecognitionStatusDto result =
                recognitionQueryService
                    .getRecognitionStatus(
                        memberId,
                        submissionId
                    );


        // 1-3. 조회 결과 반환
        return ResponseEntity.ok(result);
    }


    // ========================================
    // 2. 인식 결과 조회
    // ========================================

    @GetMapping("/{submissionId}/recognition")
    public ResponseEntity<RecognitionResultDto>
            getRecognitionResult(

        Authentication authentication,

        @PathVariable Long submissionId

    ) {

        // 2-1. 실제 로그인 회원 ID 조회
        Long memberId =
                authenticatedMemberUtil
                    .getMemberId(authentication);


        // 2-2. 인식 결과 조회
        RecognitionResultDto result =
                recognitionQueryService
                    .getRecognitionResult(
                        memberId,
                        submissionId
                    );


        // 2-3. 조회 결과 반환
        return ResponseEntity.ok(result);
    }


    // ========================================
    // 3. 원본 파일 조회
    // ========================================

    @GetMapping("/files/{fileId}")
    public ResponseEntity<Resource> getOriginalFile(

        Authentication authentication,

        @PathVariable Long fileId

    ) {

        // 3-1. 실제 로그인 회원 ID 조회
        Long memberId =
                authenticatedMemberUtil
                    .getMemberId(authentication);


        // 3-2. 회원 소유 원본 파일 조회
        return recognitionQueryService
            .getOriginalFile(
                memberId,
                fileId
            );
    }
    
 // ========================================
 // 인식 문항별 크레딧 재결제
 // ========================================

 @PostMapping("/recognition/jobs/{jobId}/payment")
 public ResponseEntity<Void> settleRecognition(

         Authentication authentication,

         @PathVariable Long jobId) {

     Long memberId =
             authenticatedMemberUtil
                 .getMemberId(authentication);

     recognitionTransactionService.settleRecognition(
             memberId,
             jobId
     );

     return ResponseEntity.noContent().build();
 }


 // ========================================
 // 미완료 인식 작업 조회
 // ========================================

 @GetMapping("/recognition/outstanding")
 public ResponseEntity<RecognitionJobDto> getOutstandingJob(

         Authentication authentication) {

     Long memberId =
             authenticatedMemberUtil
                 .getMemberId(authentication);

     RecognitionJobDto result =
             recognitionTransactionService
                 .getOutstandingJob(memberId);

     if (result == null) {

         return ResponseEntity.noContent().build();
     }

     return ResponseEntity.ok(result);
 }
}
