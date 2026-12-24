package com.simulator.service;

import java.time.LocalDate;
import java.util.UUID;

public record RangeValidationQuery(
    UUID simulationId,
    int pathIndex,
    LocalDate from,
    LocalDate to,
    String modelId,
    int horizon,
    int inner,
    int outer) {}
