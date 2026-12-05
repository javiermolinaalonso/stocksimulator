package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record StrategyParameterDto(
    String name,
    String label,
    String type,
    String defaultValue,
    @Schema(nullable = true) Integer min,
    @Schema(nullable = true) Integer max,
    List<String> options) {}
