package com.nabi.dto.leveltest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class LevelTestSubjectHistoryDto {
    private String subjectCode;
    private long totalCount;
    private boolean hasMore;
    private List<Entry> entries;
    private BigDecimal previousRate;
    private LocalDateTime previousStartedAt;

    @Getter
    @Builder
    public static class Entry {
        private Long sessionId;
        private LocalDateTime startedAt;
        private String gradeName;
        private String goal;
        private String scope;
        private String status;
        private BigDecimal scoreRate;
        private String level;
    }
}
