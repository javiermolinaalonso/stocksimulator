package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "One value per session for each series")
public record EquityCurveDto(
    @Schema(description = "Strategy equity at market") List<Double> strategy,
    @Schema(description = "Dollar-cost averaging equity at market") List<Double> dca,
    @Schema(description = "Cumulative contributed capital") List<Double> contributed) {}
