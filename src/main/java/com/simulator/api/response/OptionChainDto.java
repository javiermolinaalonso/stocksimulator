package com.simulator.api.response;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record OptionChainDto(
    UUID simulationId,
    String ticker,
    int pathIndex,
    LocalDate session,
    double spot,
    double riskFreeRate,
    List<OptionExpiryDto> expiries) {}
