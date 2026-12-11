package com.nabi.dto.weakness;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeaknessResponseDto {

    private boolean success;

    private long totalSolvedCount;

    private long totalUnresolvedCount;

    private long totalRetryableCount;

    private List<UnitWeakness> units;


    // ========================================
    // 과목별 단원 약점 분석
    // ========================================

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UnitWeakness {

        private String subjectCode;

        private String unitName;

        private long solvedCount;

        private long correctCount;

        private long incorrectCount;

        private double accuracy;

        private long unresolvedCount;

        private long retryableCount;

        private List<Long> retryableWrongNoteIds;

    }

}