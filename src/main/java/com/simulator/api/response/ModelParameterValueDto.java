package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record ModelParameterValueDto(
    String name,
    String label,
    @Schema(description = "INTEGER, CHOICE, PERCENT or DECIMAL") String type,
    @Schema(
            description =
                "Canonical stored value; PERCENT values are fractions (0.08 = 8%); DECIMAL values"
                    + " are plain decimals (0.05; 7.0)")
        String value) {}
