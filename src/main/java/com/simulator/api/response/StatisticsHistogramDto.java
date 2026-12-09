package com.simulator.api.response;

import java.util.List;

public record StatisticsHistogramDto(String id, List<StatisticsBinDto> bins) {}
