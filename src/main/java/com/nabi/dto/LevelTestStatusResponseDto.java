package com.nabi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LevelTestStatusResponseDto {

    private boolean success;

    @JsonProperty("isTestCompleted")
    private boolean testCompleted;

}