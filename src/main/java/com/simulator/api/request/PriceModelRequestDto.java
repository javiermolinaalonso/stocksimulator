package com.simulator.api.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;

public record PriceModelRequestDto(
    @NotBlank @Schema(description = "Price model id from the catalog", example = "gbm")
        String modelId,
    @Schema(
            description =
                "Model parameters by name; missing ones use the model default. Percent values"
                    + " are fractions",
            example = "{\"annualDrift\": \"0.08\", \"annualVolatility\": \"0.25\"}")
        Map<String, String> parameters) {}
