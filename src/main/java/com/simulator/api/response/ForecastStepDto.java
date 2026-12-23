package com.simulator.api.response;

import java.time.LocalDate;

public record ForecastStepDto(
    LocalDate date, PercentileBandDto price, PercentileBandDto volatility) {}
