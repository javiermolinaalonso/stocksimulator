package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record StrategyScenarioDto(
    @Schema(description = "Zero-based scenario index") int index,
    @Schema(description = "Seed of the scenario (base seed + index)") long seed,
    @Schema(description = "Close of the last candle") double finalPrice,
    BacktestMetricsDto metrics) {}
