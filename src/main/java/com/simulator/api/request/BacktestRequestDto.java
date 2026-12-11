package com.simulator.api.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.Map;

public record BacktestRequestDto(
    @NotBlank @Schema(description = "Strategy id from the catalog", example = "ma-crossover")
        String strategyId,
    @Schema(
            description = "Strategy parameters by name; missing ones use the strategy default",
            example = "{\"shortWindow\": \"7\", \"longWindow\": \"21\"}")
        Map<String, String> parameters,
    @NotNull
        @PositiveOrZero(message = "El capital inicial debe ser 0 o mayor")
        @Schema(description = "Starting cash in account currency", example = "10000")
        Double initialCapital,
    @NotNull
        @DecimalMin(value = "0", message = "La comisión debe estar entre 0 y 5 %")
        @DecimalMax(value = "5", message = "La comisión debe estar entre 0 y 5 %")
        @Schema(description = "Commission as percent of the traded amount, 0 to 5", example = "0.1")
        Double commissionPercent,
    @PositiveOrZero(message = "La aportación mensual debe ser 0 o mayor")
        @Schema(
            description =
                "Credited on the first session of each calendar month, the first of the series"
                    + " included; null or absent is 0",
            example = "500")
        Double monthlyContribution) {

  @AssertTrue(message = "El capital inicial y la aportación mensual no pueden ser ambos 0")
  public boolean hasCapitalOrContribution() {
    return initialCapital == null
        || initialCapital != 0
        || (monthlyContribution != null && monthlyContribution != 0);
  }
}
