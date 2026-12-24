package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record RangeMissesDto(
    int count,
    @Schema(description = "Null when there are no misses on this side", nullable = true)
        Double medianPercent,
    @Schema(description = "Null when there are no misses on this side", nullable = true)
        Double p90Percent,
    @Schema(description = "Null when there are no misses on this side", nullable = true)
        Double maxPercent,
    int over1,
    int over3,
    int over5) {}
