package com.simulator.api.response;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ForecastDto(
    UUID simulationId,
    String ticker,
    int pathIndex,
    LocalDate session,
    double lastClose,
    String model,
    int horizon,
    List<ForecastParameterDto> parameters,
    List<ForecastStepDto> steps) {}
