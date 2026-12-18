package com.nabi.dto.point;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PointHistoryResponseDto {

    private Long pointId;

    private String type;

    private Long amount;

    private Long balance;

    private String content;

    private String refType;

    private Long refId;

    private LocalDateTime createdAt;
}