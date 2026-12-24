package com.simulator.domain.forecast.range;

/** Resumen de un tramo, con la menor y la mayor volatilidad reciente observadas en él. */
public record VolatilitySummary(
    VolatilityLevel level, double lowest, double highest, RangeSummary summary) {}
