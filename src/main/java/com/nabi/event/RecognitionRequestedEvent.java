package com.nabi.event;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class RecognitionRequestedEvent {

    // 실행할 인식 작업 ID
    private final Long jobId;

    // 최대 인식 가능 문항 수
    private final int maxQuestions;

}