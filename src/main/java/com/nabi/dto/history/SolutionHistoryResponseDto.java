package com.nabi.dto.history;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SolutionHistoryResponseDto {

    // 조회 성공 여부
    private Boolean success;

    // 조회 날짜
    private String date;

    // 풀이내역 목록
    private List<SolutionHistoryItemDto> records;

    // 조건에 해당하는 전체 기록 수
    private Long totalCount;

    // 현재 페이지 번호
    private Integer page;

    // 페이지당 조회 개수
    private Integer size;

    // 전체 페이지 수
    private Integer totalPages;

    // 다음 페이지 존재 여부
    private Boolean hasNext;

    // 응답 메시지
    private String message;

}