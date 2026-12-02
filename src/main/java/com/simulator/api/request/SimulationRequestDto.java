package com.simulator.api.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDate;

public record SimulationRequestDto(
    @NotBlank
        @Schema(
            description = "Ticker symbol; duplicates are stored as ACME-001, ACME-002...",
            example = "ACME")
        String ticker,
    @NotNull
        @Schema(
            description = "First calendar date; candles start on the next trading day",
            example = "2026-01-02")
        LocalDate startDate,
    @Min(1)
        @Schema(
            description = "Number of trading days; defaults to 252 (one trading year)",
            example = "252")
        Integer days,
    @Min(1)
        @Schema(
            description = "Independent Monte Carlo scenarios; path i uses seed + i. Defaults to 1",
            example = "1")
        Integer paths,
    @Schema(description = "Base seed; path i uses seed + i. Defaults to 0", example = "42")
        Long seed,
    @Positive @Schema(description = "Initial price in account currency", example = "100.0")
        double initialPrice,
    @Schema(description = "Expected annual log drift (0.08 means 8%)", example = "0.08")
        double annualDrift,
    @PositiveOrZero
        @Schema(description = "Annualized volatility (0.25 means 25%)", example = "0.25")
        double annualVolatility) {}
