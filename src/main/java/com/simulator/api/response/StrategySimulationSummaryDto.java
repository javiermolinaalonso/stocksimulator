package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record StrategySimulationSummaryDto(
    DistributionDto totalReturnPercent,
    DistributionDto maxDrawdownPercent,
    DistributionDto tradeCount,
    @Schema(
            description = "Null when no scenario has trades",
            types = {"object", "null"},
            implementation = DistributionDto.class)
        DistributionDto winRatePercent,
    @Schema(description = "Percent of scenarios with a positive return") double profitablePercent,
    DistributionDto contributedCapital,
    DistributionDto finalCapital,
    DistributionDto profit,
    DistributionDto dcaReturnPercent,
    @Schema(description = "Strategy final value minus DCA final value")
        DistributionDto dcaDifference,
    DistributionDto uninvestedCash,
    @Schema(description = "Percent of scenarios ending above DCA") double beatDcaPercent,
    DistributionDto dcaProfit,
    DistributionDto dcaFinalCapital,
    DistributionDto dcaMaxDrawdownPercent,
    DistributionDto dcaTradeCount,
    DistributionDto dcaWinRatePercent) {}
