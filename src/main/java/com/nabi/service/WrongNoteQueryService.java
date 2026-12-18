package com.nabi.service;

import com.nabi.dto.wrongnote.WrongNoteDetailDto;
import com.nabi.dto.wrongnote.WrongNoteListResponseDto;

public interface WrongNoteQueryService {

    // 1. 오답노트 목록 조회
    default WrongNoteListResponseDto getWrongNotes(
            Long memberId,
            String keyword,
            String subjectCode,
            String learningType,
            String status
    ) {
        return getWrongNotes(memberId, keyword, subjectCode, learningType, status, 0, 9);
    }

    WrongNoteListResponseDto getWrongNotes(
            Long memberId,
            String keyword,
            String subjectCode,
            String learningType,
            String status,
            int page,
            int size
    );

    // 2. 오답노트 상세 조회
    WrongNoteDetailDto getWrongNoteDetail(
            Long memberId,
            Long wrongNoteId
    );
}
