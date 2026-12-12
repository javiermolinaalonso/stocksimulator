package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record BacktestMetricsDto(
    double initialCapital,
    double finalCapital,
    double totalReturnPercent,
    int tradeCount,
    int winningTrades,
    @Schema(description = "Null when there are no trades", nullable = true) Double winRatePercent,
    @Schema(description = "Maximum drawdown as a positive percentage") double maxDrawdownPercent,
    @Schema(description = "Initial capital plus every monthly contribution")
        double contributedCapital,
    @Schema(description = "Final capital minus contributed capital") double profit,
    @Schema(description = "Cash not invested at the end of the series") double uninvestedCash,
    @Schema(description = "Final capital of the DCA baseline, buying on each contribution")
        double dcaFinalCapital,
    @Schema(description = "DCA baseline return over the contributed capital, in percent")
        double dcaReturnPercent,
    @Schema(description = "Strategy final capital minus DCA final capital") double dcaDifference,
    @Schema(description = "Maximum drawdown of the DCA baseline as a positive percentage")
        double dcaMaxDrawdownPercent,
    @Schema(description = "Number of purchases made by the DCA baseline") int dcaTradeCount,
    @Schema(description = "DCA purchases ending in profit") int dcaWinningTrades,
    @Schema(description = "Percent of DCA purchases ending in profit") double dcaWinRatePercent) {}
