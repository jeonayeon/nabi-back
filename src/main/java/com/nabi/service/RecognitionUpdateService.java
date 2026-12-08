package com.nabi.service;

import com.nabi.dto.SubmittedQuestionDto;
import com.nabi.dto.recognition.QuestionUpdateRequestDto;

public interface RecognitionUpdateService {

    // 인식 문항 수정
    SubmittedQuestionDto updateQuestion(
        Long memberId,
        Long submissionId,
        Long questionId,
        QuestionUpdateRequestDto request
    );

}