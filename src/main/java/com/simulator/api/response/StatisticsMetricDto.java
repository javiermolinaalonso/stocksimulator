package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record StatisticsMetricDto(
    String id,
    MetricUnitDto unit,
    @Schema(description = "Null when not computable", nullable = true) Double value,
    @Schema(description = "Value expected under a normal distribution, if any", nullable = true)
        Double reference) {}
