package com.simulator.domain.forecast;

import java.time.LocalDate;

public record ForecastStep(
    LocalDate date, PercentileBand price, PercentileBand annualizedVolatility) {}
