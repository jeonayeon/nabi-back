package com.nabi.service;

import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.nabi.client.AiRecognitionClient;

import com.nabi.dto.SubmittedQuestionDto;
import com.nabi.dto.recognition.AiRecognitionResponseDto;
import com.nabi.dto.recognition.RecognitionRetryContextDto;
import com.nabi.dto.recognition.RecognitionRetryResponseDto;

import com.nabi.util.FileStorageUtil;
import com.nabi.util.RecognitionRetryPolicy;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecognitionRetryServiceImpl
        implements RecognitionRetryService {

    private final RecognitionRetryTransactionService
            recognitionRetryTransactionService;

    private final AiRecognitionClient
            aiRecognitionClient;

    private final FileStorageUtil
            fileStorageUtil;


    // 최대 재검사 횟수
    private static final int MAX_RETRY_COUNT = RecognitionRetryPolicy.MAX_RETRY_COUNT;

    // ========================================
    // 1. 개별 문항 재검사
    // ========================================

    @Override
    public RecognitionRetryResponseDto retryQuestion(

        Long memberId,

        Long submissionId,

        Long questionId

    ) {

        // 1-1. 재검사 시작 및 횟수 증가
        RecognitionRetryContextDto context =
                recognitionRetryTransactionService
                    .startRetry(

                        memberId,

                        submissionId,

                        questionId

                    );


        try {

            // 1-2. 기존 원본 파일 경로 조회
            Path filePath =
                    fileStorageUtil.getFilePath(
                        context.getStorageKey()
                    );


            // 1-3. 원본 파일 존재 여부 확인
            validateOriginalFile(filePath);


            // 1-4. FastAPI 재검사 요청
            AiRecognitionResponseDto aiResult =
                    aiRecognitionClient.retryRecognition(

                        filePath,

                        context.getMimeType(),

                        context.getSubjectCode(),

                        context.getQuestionNo(),

                        context.getPreviousQuestion()

                    );


            // 1-5. AI 사용량 로그 기록
            log.info(

                "문항 재검사 AI 사용량 - " +
                "questionId: {}, inputTokens: {}, " +
                "outputTokens: {}, totalTokens: {}",

                questionId,

                aiResult.getUsage().getInputTokens(),

                aiResult.getUsage().getOutputTokens(),

                aiResult.getUsage().getTotalTokens()

            );


            // 1-6. 재검사 결과 DB 저장
            SubmittedQuestionDto updatedQuestion =
                    recognitionRetryTransactionService
                        .completeRetry(

                            context,

                            aiResult

                        );


            // 1-7. 최종 응답 생성
            return buildRetryResponse(

                context,

                updatedQuestion

            );


        } catch (Exception e) {

            // 1-8. 재검사 실패 처리
            handleRetryFailure(

                context,

                e

            );


            if (e instanceof ResponseStatusException) {

                throw (ResponseStatusException) e;
            }


            throw new ResponseStatusException(

                HttpStatus.BAD_GATEWAY,

                "AI 문항 재검사에 실패했습니다.",

                e

            );
        }
    }


    // ========================================
    // 2. 원본 파일 검증
    // ========================================

    private void validateOriginalFile(
        Path filePath
    ) {

        if (

            filePath == null

            || !Files.isRegularFile(filePath)

            || !Files.isReadable(filePath)

        ) {

            throw new ResponseStatusException(

                HttpStatus.NOT_FOUND,

                "재검사할 원본 파일을 찾을 수 없습니다."

            );
        }
    }


    // ========================================
    // 3. 재검사 최종 응답 생성
    // ========================================

    private RecognitionRetryResponseDto buildRetryResponse(

        RecognitionRetryContextDto context,

        SubmittedQuestionDto question

    ) {

        // 현재 재검사 횟수
        int retryCount =
                question.getRecognitionRetryCount();


        // 남은 재검사 횟수
        int remainingRetryCount =
                Math.max(

                    0,

                    MAX_RETRY_COUNT - retryCount

                );


        // 사용자 확인 필요 여부
        boolean needsReview =
                Boolean.TRUE.equals(
                    question.getNeedsReview()
                );


        // 추가 재검사 가능 여부
        boolean canRetry =
                Boolean.TRUE.equals(
                    question.getCanRetryRecognition()
                );


        // 결과 안내 메시지
        String message;


        if (!needsReview) {

            message =
                "문항 재검사가 완료되었습니다.";

        } else if (remainingRetryCount == 0) {

            message =
                "재검사 가능 횟수를 모두 사용했습니다. " +
                "인식 결과를 확인해 주세요.";

        } else {

            message =
                "재검사가 완료되었지만 " +
                "아직 확인이 필요한 내용이 있습니다.";
        }


        return RecognitionRetryResponseDto.builder()

                .submissionId(
                    context.getSubmissionId()
                )

                .questionId(
                    context.getQuestionId()
                )

                .success(true)

                .retryCount(retryCount)

                .maxRetryCount(MAX_RETRY_COUNT)

                .remainingRetryCount(
                    remainingRetryCount
                )

                .canRetry(canRetry)

                .needsReview(needsReview)

                .message(message)

                .question(question)

                .build();
    }


    // ========================================
    // 4. 재검사 실패 처리
    // ========================================

    private void handleRetryFailure(

        RecognitionRetryContextDto context,

        Exception exception

    ) {

        log.error(

            "문항 재검사 실패 - " +
            "submissionId: {}, questionId: {}, errorType: {}",

            context.getSubmissionId(),

            context.getQuestionId(),

            exception.getClass().getSimpleName()

        );


        try {

            // 기존 데이터 유지 및 진행 상태 해제
            recognitionRetryTransactionService
                .failRetry(context);

        } catch (Exception cleanupException) {

            log.error(

                "재검사 진행 상태 해제 실패 - questionId: {}",

                context.getQuestionId(),

                cleanupException

            );
        }
    }

}