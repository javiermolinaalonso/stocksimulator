package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SimulationResponseDto(
    UUID id,
    String ticker,
    @Schema(description = "Origin of the series. For TWELVE_DATA, seed does not apply and is 0")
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
    @Schema(
            description = "Generation model; null for real-market assets",
            types = {"object", "null"},
            implementation = GenerationModelDto.class)
        GenerationModelDto model,
    List<PathDto> paths) {}
