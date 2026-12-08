package com.nabi.event;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.nabi.service.RecognitionService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class RecognitionEventListener {

    private final RecognitionService recognitionService;

    // ========================================
    // 업로드 완료 후 AI 인식 작업 실행
    // ========================================

    @Async("recognitionExecutor")
    @TransactionalEventListener(
        phase = TransactionPhase.AFTER_COMMIT
    )
    public void handleRecognitionRequest(
        RecognitionRequestedEvent event
    ) {

        log.info(
            "AI 인식 이벤트 수신 - jobId: {}, maxQuestions: {}",
            event.getJobId(),
            event.getMaxQuestions()
        );

        recognitionService.recognizeSubmission(
            event.getJobId(),
            event.getMaxQuestions()
        );
    }

}