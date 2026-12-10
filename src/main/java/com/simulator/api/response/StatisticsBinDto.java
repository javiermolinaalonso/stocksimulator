package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Equal-width range of a frequency histogram")
public record StatisticsBinDto(
    double lower,
    double upper,
    @Schema(description = "Fraction of the observations in the range") double share,
    @Schema(
            description =
                "Fraction a normal distribution would put in the range; null if undefined",
            nullable = true)
        Double normalShare) {}
