package com.simulator.api.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record TickerImportRequestDto(
    @NotBlank
        @Schema(
            description = "Yahoo Finance symbol, case-insensitive: AAPL, SAN.MC, ^GSPC, BRK-B",
            example = "AAPL")
        String ticker,
    @NotNull @Schema(description = "First day of the period, inclusive", example = "2025-12-07")
        LocalDate from,
    @NotNull @Schema(description = "Last day of the period, inclusive", example = "2026-12-07")
        LocalDate to) {}
