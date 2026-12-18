package com.nabi.dto.wrongnote;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WrongNoteListResponseDto {

    // ========================================
    // 1. 응답 상태
    // ========================================
    private Boolean success;

    // ========================================
    // 2. 전체 오답노트 통계
    // ========================================
    private long totalCount;
    private long unresolvedCount;
    private long resolvedCount;

    // ========================================
    // 3. 검색 및 필터링 결과 개수
    // ========================================
    private long filteredCount;

    // DB 페이지 정보 (0-based)
    private int page;
    private int size;
    private long totalPages;

    // ========================================
    // 4. 오답노트 목록
    // ========================================
    private List<WrongNoteListItemDto> wrongNotes;

    // ========================================
    // 5. 응답 메시지
    // ========================================
    private String message;
}
