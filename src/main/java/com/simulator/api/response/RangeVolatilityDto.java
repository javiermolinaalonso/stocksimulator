package com.simulator.api.response;

public record RangeVolatilityDto(
    RangeVolatilityLevelDto level,
    double lowestPercent,
    double highestPercent,
    RangeSummaryDto summary) {}
