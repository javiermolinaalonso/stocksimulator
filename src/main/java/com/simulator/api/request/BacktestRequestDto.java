package com.simulator.api.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.Map;

public record BacktestRequestDto(
    @NotBlank @Schema(description = "Strategy id from the catalog", example = "ma-crossover")
        String strategyId,
    @Schema(
            description = "Strategy parameters by name; missing ones use the strategy default",
            example = "{\"shortWindow\": \"7\", \"longWindow\": \"21\"}")
        Map<String, String> parameters,
    @NotNull
        @Positive(message = "El capital inicial debe ser mayor que 0")
        @Schema(description = "Starting cash in account currency", example = "10000")
        Double initialCapital,
    @NotNull
        @DecimalMin(value = "0", message = "La comisión debe estar entre 0 y 5 %")
        @DecimalMax(value = "5", message = "La comisión debe estar entre 0 y 5 %")
        @Schema(description = "Commission as percent of the traded amount, 0 to 5", example = "0.1")
        Double commissionPercent) {}
