package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record BacktestMetricsDto(
    double initialCapital,
    double finalCapital,
    double totalReturnPercent,
    double buyAndHoldReturnPercent,
    @Schema(description = "Strategy return minus buy and hold return, in percentage points")
        double excessReturnPoints,
    int tradeCount,
    int winningTrades,
    @Schema(description = "Null when there are no trades", nullable = true) Double winRatePercent,
    @Schema(description = "Maximum drawdown as a positive percentage") double maxDrawdownPercent) {}
