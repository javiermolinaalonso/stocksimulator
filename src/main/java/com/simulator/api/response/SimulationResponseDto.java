package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SimulationResponseDto(
    UUID id,
    String ticker,
    @Schema(
            description =
                "Origin of the series. For YAHOO_FINANCE, seed, annualDrift and annualVolatility do"
                    + " not apply and are 0")
        AssetSourceDto source,
    @Schema(
            description = "Real-market data; null for simulated assets",
            types = {"object", "null"},
            implementation = MarketDataDto.class)
        MarketDataDto market,
    LocalDate startDate,
    int days,
    int pathCount,
    long seed,
    double initialPrice,
    double annualDrift,
    double annualVolatility,
    List<PathDto> paths) {}
