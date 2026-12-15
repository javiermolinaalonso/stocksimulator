package com.simulator.api.response;

public record OptionContractDto(
    double bid,
    double mid,
    double ask,
    double impliedVolatility,
    double delta,
    double gamma,
    double theta,
    double vega,
    long volume,
    long openInterest) {}
