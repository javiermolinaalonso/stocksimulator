package com.simulator.api.response;

import java.util.List;
import java.util.UUID;

public record BacktestResponseDto(
    UUID simulationId,
    int pathIndex,
    String strategyId,
    BacktestMetricsDto metrics,
    List<TradeDto> trades,
    List<IndicatorLineDto> indicators,
    List<ContributionDto> contributions,
    EquityCurveDto equity) {}
