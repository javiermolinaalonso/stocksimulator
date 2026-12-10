package com.simulator.api.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;

public record StrategySimulationRequestDto(
    @NotNull
        @Schema(
            description = "First calendar date; candles start on the next trading day",
            example = "2026-12-05")
        LocalDate startDate,
    @NotNull
        @Min(1)
        @Schema(description = "Number of trading days per scenario, 1 to 5040", example = "252")
        Integer days,
    @NotNull
        @Min(1)
        @Schema(
            description = "Independent scenarios, 1 to 100; scenario i uses seed + i",
            example = "50")
        Integer paths,
    @NotNull @Schema(description = "Base seed; scenario i uses seed + i", example = "42") Long seed,
    @NotNull @Positive @Schema(description = "Initial price in account currency", example = "100.0")
        Double initialPrice,
    @NotNull @Valid @Schema(description = "Price model and its parameters")
        PriceModelRequestDto model,
    @NotNull @Valid BacktestRequestDto strategy) {}
