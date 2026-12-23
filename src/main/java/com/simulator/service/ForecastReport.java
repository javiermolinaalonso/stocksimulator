package com.simulator.service;

import com.simulator.domain.forecast.Forecast;
import java.util.UUID;

public record ForecastReport(UUID simulationId, String ticker, int pathIndex, Forecast forecast) {}
