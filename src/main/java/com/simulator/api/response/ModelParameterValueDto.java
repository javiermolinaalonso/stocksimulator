package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record ModelParameterValueDto(
    String name,
    String label,
    @Schema(description = "INTEGER, CHOICE or PERCENT") String type,
    @Schema(description = "Canonical stored value; PERCENT values are fractions (0.08 = 8%)")
        String value) {}
