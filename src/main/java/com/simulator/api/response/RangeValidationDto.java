package com.simulator.api.response;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record RangeValidationDto(
    UUID simulationId,
    String ticker,
    int pathIndex,
    LocalDate from,
    LocalDate to,
    String model,
    int horizon,
    int inner,
    int outer,
    int evaluated,
    RangeExclusionsDto excluded,
    RangeSummaryDto summary,
    List<RangeYearDto> byYear,
    List<RangeVolatilityDto> byVolatility,
    List<RangeDayDto> days) {}
