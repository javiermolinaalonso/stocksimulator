package com.simulator.domain.forecast;

import java.time.LocalDate;
import java.util.List;

public record Forecast(
    ForecastMethod method,
    LocalDate session,
    double lastClose,
    ForecastFit fit,
    List<ForecastStep> steps) {

  public Forecast {
    steps = List.copyOf(steps);
  }
}
