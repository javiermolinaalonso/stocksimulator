package com.simulator.api.response;

import java.util.List;

public record StatisticsSectionDto(
    String id,
    List<StatisticsMetricDto> metrics,
    List<StatisticsHistogramDto> histograms,
    List<CorrelogramDto> correlograms) {}
