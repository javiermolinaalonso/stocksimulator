package com.simulator.service;

import com.simulator.domain.forecast.range.RangeValidation;
import com.simulator.domain.forecast.walkforward.Exclusions;
import com.simulator.domain.forecast.walkforward.WalkForwardPlan;
import java.util.UUID;

public record RangeValidationReport(
    UUID simulationId,
    String ticker,
    int pathIndex,
    WalkForwardPlan plan,
    Exclusions exclusions,
    RangeValidation validation) {}
