package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record StrategyScenarioDetailDto(
    @Schema(description = "Zero-based scenario index") int index,
    @Schema(description = "Seed of the scenario (base seed + index)") long seed,
    GenerationModelDto model,
    List<CandleDto> candles,
    BacktestMetricsDto metrics,
    List<TradeDto> trades,
    List<IndicatorLineDto> indicators) {}
