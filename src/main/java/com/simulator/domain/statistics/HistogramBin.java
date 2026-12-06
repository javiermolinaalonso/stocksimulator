package com.simulator.domain.statistics;

public record HistogramBin(double lower, double upper, int count, int positiveCount) {}
