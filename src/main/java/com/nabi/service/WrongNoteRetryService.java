package com.nabi.service;

import com.nabi.dto.wrongnote.WrongNoteRetryRequestDto;
import com.nabi.dto.wrongnote.WrongNoteRetryResponseDto;

public interface WrongNoteRetryService {

    // ========================================
    // 1. 오답노트 재풀이 및 채점
    // ========================================
    WrongNoteRetryResponseDto retry(
            Long memberId,
            Long wrongNoteId,
            WrongNoteRetryRequestDto request
    );
}