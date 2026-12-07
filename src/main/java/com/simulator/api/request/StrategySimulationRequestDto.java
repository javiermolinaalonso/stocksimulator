package com.simulator.api.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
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
    @NotNull @Schema(description = "Expected annual log drift (0.08 means 8%)", example = "0.08")
        Double annualDrift,
    @NotNull
        @PositiveOrZero
        @Schema(description = "Annualized volatility (0.25 means 25%)", example = "0.25")
        Double annualVolatility,
    @NotNull @Valid BacktestRequestDto strategy) {}
