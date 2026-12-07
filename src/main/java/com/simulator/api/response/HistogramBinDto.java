package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Equal-width return range; the last one includes its upper edge")
public record HistogramBinDto(
    double lowerPercent,
    double upperPercent,
    @Schema(description = "Scenarios in the range") int count,
    @Schema(description = "Scenarios in the range with a positive return") int profitableCount) {}
