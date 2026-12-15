package com.simulator.domain.option;

public record OptionValuation(
    double price, double delta, double gamma, double theta, double vega) {}
