package com.simulator.api.response;

import java.time.LocalDate;

public record CandleDto(
    LocalDate date, double open, double high, double low, double close, long volume) {}
