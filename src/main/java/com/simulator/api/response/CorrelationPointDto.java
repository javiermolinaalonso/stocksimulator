package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record CorrelationPointDto(
    int lag, @Schema(description = "Null when not computable", nullable = true) Double value) {}
