package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record CorrelogramDto(
    String id,
    @Schema(
            description = "White-noise band (plus or minus); null when it does not apply",
            nullable = true)
        Double band,
    List<CorrelationPointDto> points) {}
