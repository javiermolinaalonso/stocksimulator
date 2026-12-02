package com.simulator.api.response;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SimulationResponseDto(
    UUID id,
    String ticker,
    LocalDate startDate,
    int days,
    int pathCount,
    long seed,
    double initialPrice,
    double annualDrift,
    double annualVolatility,
    List<PathDto> paths) {}
