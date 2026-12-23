package com.simulator.domain.estimation;

import com.simulator.domain.engine.GjrGarchParameters;

public record GjrGarchEstimate(
    GjrGarchParameters parameters, double nextDailyVariance, double logLikelihood, int sessions) {}
