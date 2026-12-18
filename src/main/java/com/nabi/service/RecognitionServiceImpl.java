package com.nabi.service;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.nabi.client.AiRecognitionClient;

import com.nabi.dto.recognition.AiRecognitionResponseDto;
import com.nabi.dto.recognition.RecognitionFileResultDto;

import com.nabi.entity.ProblemSubmission;
import com.nabi.entity.RecognitionJob;
import com.nabi.entity.SubmissionFile;

import com.nabi.repository.ProblemSubmissionRepository;
import com.nabi.repository.RecognitionJobRepository;
import com.nabi.repository.SubmissionFileRepository;

import java.util.UUID;

import com.nabi.dto.recognition.AiUsageDto;
import com.nabi.service.aiLog.AiLogService;
import com.nabi.util.FileStorageUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecognitionServiceImpl
        implements RecognitionService {

    private final RecognitionJobRepository recognitionJobRepository;
    
    private final AiLogService aiLogService;

    private final ProblemSubmissionRepository problemSubmissionRepository;

    private final SubmissionFileRepository submissionFileRepository;

    private final FileStorageUtil fileStorageUtil;

    private final AiRecognitionClient aiRecognitionClient;

    private final RecognitionTransactionService recognitionTransactionService;


    // ========================================
    // 1. AI 문제 인식 작업 실행
    // ========================================

    @Override
    public void recognizeSubmission(

        Long jobId,
        int maxQuestions

    ) {

        // 1-1. 요청값 검증
        if (jobId == null) {

            throw new IllegalArgumentException(
                "인식 작업 ID가 필요합니다."
            );
        }

        if (maxQuestions < 1 || maxQuestions > 150) {

            throw new IllegalArgumentException(
                "인식 가능 문항 수가 올바르지 않습니다."
            );
        }


        // 1-2. 인식 작업 시작
        boolean started =
                recognitionTransactionService
                    .startRecognition(jobId);


        // 이미 실행 중이거나 완료된 작업
        if (!started) {

            log.warn(
                "인식 작업 실행 생략 - jobId: {}",
                jobId
            );

            return;
        }


        try {

            // ========================================
            // 2. 인식 대상 데이터 조회
            // ========================================

            RecognitionJob job =
                    recognitionJobRepository.findById(jobId)
                        .orElseThrow(() ->
                            new IllegalArgumentException(
                                "인식 작업이 존재하지 않습니다."
                            )
                        );


            ProblemSubmission submission =
                    problemSubmissionRepository
                        .findById(job.getSubmissionId())
                        .orElseThrow(() ->
                            new IllegalArgumentException(
                                "문제 제출 정보가 존재하지 않습니다."
                            )
                        );


            // 2-1. 과목 코드 확인
            if (submission.getSubjectCode() == null) {

                throw new IllegalStateException(
                    "선택 과목 정보가 없습니다."
                );
            }

            String subjectCode =
                    submission.getSubjectCode()
                              .getSubjectCode();
            

	         // ========================================
	         // 직접 입력(TEXT) AI 인식 처리
	         // ========================================
	
	         if ("TEXT".equals(submission.getInputType())) {
	
	             // 1. 직접 입력 원본 조회
	             String originalText = submission.getOriginalText();
	
	             // 2. 원본 텍스트 존재 여부 검증
	             if (originalText == null || originalText.isBlank()) {
	
	                 throw new IllegalStateException(
	                     "직접 입력한 문제 원본이 존재하지 않습니다."
	                 );
	             }
	
	             // 3. 직접 입력 AI 인식 요청 로그
	             log.info(
	                 "직접 입력 AI 인식 시작 - jobId: {}, submissionId: {}",
	                 jobId,
	                 submission.getSubmissionId()
	             );
	
	             // 4. Python 직접 입력 AI 인식 API 호출
	             AiRecognitionResponseDto result =
	                     aiRecognitionClient.recognizeText(
	                         originalText,
	                         subjectCode,
	                         maxQuestions
	                     );
	             
	             // AI 직접 입력 인식 사용량 저장
	             saveRecognitionUsage(
	                 submission,
	                 jobId,
	                 null,
	                 result
	             );
	
	             // 5. 직접 입력 인식 결과 DTO 생성
	             RecognitionFileResultDto textResult =
	                     RecognitionFileResultDto.builder()
	                         .fileId(null)
	                         .recognitionResult(result)
	                         .build();
	
	             // 6. 인식 결과 DB 저장
	             recognitionTransactionService.saveRecognitionResult(
	                 jobId,
	                 List.of(textResult),
	                 maxQuestions
	             );

	             // 실제 인식 문항 수에 따른 추가 결제
	             trySettleRecognition(
	                 submission.getMember().getMemberId(),
	                 jobId
	             );
	
	             // 7. 직접 입력 AI 인식 완료 로그
	             log.info(
	                 "직접 입력 AI 인식 완료 - jobId: {}, questionCount: {}",
	                 jobId,
	                 result.getQuestionCount()
	             );
	
	             // 8. 기존 이미지/PDF 인식 로직 실행 방지
	             return;
	         }

	         // 2-2. 원본 파일 목록 조회
	         List<SubmissionFile> files =
	                 submissionFileRepository
	                     .findBySubmission_SubmissionIdOrderBySortNoAsc(
	                         submission.getSubmissionId()
	                     );

	         if (files.isEmpty()) {

	             throw new IllegalStateException(
	                 "인식할 원본 파일이 없습니다."
	             );
	         }

            // ========================================
            // 3. 파일별 AI 인식 요청
            // ========================================

            int remainingQuestions = maxQuestions;

            List<RecognitionFileResultDto> fileResults =
                    new ArrayList<>();


            for (SubmissionFile file : files) {

                // 3-1. 남은 문항 수가 없다면 중단
                if (remainingQuestions <= 0) {

                    break;
                }


                // 3-2. 저장된 원본 파일 경로 조회
                Path filePath =
                        fileStorageUtil.getFilePath(
                            file.getStorageKey()
                        );


                // 3-3. FastAPI 문제 인식 요청
                AiRecognitionResponseDto result =
                        aiRecognitionClient.recognize(

                            filePath,

                            file.getMimeType(),

                            subjectCode,

                            remainingQuestions

                        );
                
                // 파일별 AI 인식 사용량 저장
                saveRecognitionUsage(
                    submission,
                    jobId,
                    file.getFileId(),
                    result
                );


                // 3-4. 파일별 인식 결과 저장
                fileResults.add(

                    RecognitionFileResultDto.builder()

                        .fileId(file.getFileId())

                        .recognitionResult(result)

                        .build()

                );


                // 3-5. 남은 인식 가능 문항 수 계산
                remainingQuestions -=
                        result.getQuestionCount();


                log.info(
                    "파일 인식 완료 - jobId: {}, fileId: {}, "
                    + "questionCount: {}, remainingQuestions: {}",

                    jobId,

                    file.getFileId(),

                    result.getQuestionCount(),

                    remainingQuestions
                );
            }


            // ========================================
            // 4. AI 인식 결과 DB 저장
            // ========================================

            if (fileResults.isEmpty()) {

                throw new IllegalStateException(
                    "저장할 인식 결과가 없습니다."
                );
            }


            recognitionTransactionService
            .saveRecognitionResult(
                jobId,
                fileResults,
                maxQuestions
            );

	        // 실제 인식 문항 수에 따른 추가 결제
	        trySettleRecognition(
	            submission.getMember().getMemberId(),
	            jobId
	        );


            log.info(
                "AI 문제 인식 작업 완료 - jobId: {}",
                jobId
            );


        } catch (Exception e) {

            // ========================================
            // 5. 인식 실패 처리
            // ========================================

            log.error(
                "AI 문제 인식 작업 실패 - jobId: {}, type: {}",
                jobId,
                e.getClass().getSimpleName()
            );

            recognitionTransactionService.failRecognition(

                jobId,

                "문제 인식 처리 중 오류가 발생했습니다. ("
                + e.getClass().getSimpleName()
                + ")"

            );
        }
    }
    
 // ========================================
 // 인식 문항별 크레딧 추가 결제 요청
 // ========================================

 private void trySettleRecognition(
         Long memberId,
         Long jobId) {

     try {

         recognitionTransactionService
             .settleRecognition(
                 memberId,
                 jobId
             );

         log.info(
             "AI 인식 추가 결제 완료 - jobId: {}",
             jobId
         );

     } catch (RuntimeException e) {

         // 추가 결제 실패 시 저장된 인식 결과 유지
         // PAYMENT_PENDING 상태에서 추후 재결제 가능

         log.warn(
             "AI 인식 추가 결제 미완료 - jobId: {}",
             jobId,
             e
         );
     }
 }
    
 // ========================================
 // AI 문제 인식 사용량 공통 저장
 // ========================================

 private void saveRecognitionUsage(

     ProblemSubmission submission,
     Long jobId,
     Long fileId,
     AiRecognitionResponseDto result

 ) {

     if (result == null || result.getUsage() == null) {

         log.warn(
             "AI 인식 사용량 누락 - jobId: {}",
             jobId
         );

         return;
     }

     AiUsageDto usage = result.getUsage();

     try {

         String requestId =
             "recognition:" + jobId
             + ":" + (fileId == null ? "TEXT" : fileId)
             + ":" + UUID.randomUUID();

         aiLogService.recordUsage(

             submission.getMember().getMemberId(),

             "AI_RECOGNITION",

             requestId,

             usage.getModel(),

             usage.getInputTokens(),

             usage.getOutputTokens(),

             usage.getElapsedSeconds()

         );

     } catch (Exception e) {

         // 사용량 저장 실패가 문제 인식에 영향을 주지 않도록 처리
         log.error(
             "AI 인식 사용량 저장 실패 - jobId: {}, fileId: {}",
             jobId,
             fileId,
             e
         );
     }
 }

}