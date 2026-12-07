package com.simulator.api.response;

import java.util.List;

public record StrategySimulationResponseDto(
    int scenarioCount,
    StrategySimulationSummaryDto summary,
    List<HistogramBinDto> histogram,
    List<StrategyScenarioDto> scenarios) {}
