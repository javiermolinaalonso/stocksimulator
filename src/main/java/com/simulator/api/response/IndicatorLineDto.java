package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record IndicatorLineDto(
    @Schema(example = "SMA 7") String label,
    @ArraySchema(
            arraySchema =
                @Schema(
                    description =
                        "One value per candle; null where the indicator does not exist yet"),
            schema = @Schema(nullable = true))
        List<Double> values) {}
