package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record RangeDayDto(
    LocalDate date,
    LocalDate expiry,
    double close,
    double innerLower,
    double innerUpper,
    double outerLower,
    double outerUpper,
    double finalClose,
    double lowest,
    double highest,
    RangePositionDto position,
    @Schema(description = "Null inside the outer band", nullable = true) Double missPercent,
    boolean touched,
    double recentVolatilityPercent) {}
