package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record GenerationModelDto(
    String id,
    String name,
    @Schema(description = "Reference annual volatility of the model, as a fraction")
        double referenceVolatility,
    @Schema(description = "Parameters in the order of the model descriptor")
        List<ModelParameterValueDto> parameters) {}
