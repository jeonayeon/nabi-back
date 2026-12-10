package com.nabi.service;

import com.nabi.dto.weakness.WeaknessResponseDto;

public interface WeaknessService {

    WeaknessResponseDto getWeakness(Long memberId);

}