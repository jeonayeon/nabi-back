package com.nabi.service;

import com.nabi.dto.today.TodayStatisticsDto;

public interface TodayStatisticsService {

    TodayStatisticsDto getStatistics(Long memberId);

}	