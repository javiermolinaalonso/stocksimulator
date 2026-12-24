package com.simulator.domain.forecast.walkforward;

import com.simulator.domain.forecast.ForecastMethod;
import com.simulator.domain.forecast.Forecaster;
import java.time.LocalDate;
import java.util.Objects;

public record WalkForwardPlan(LocalDate from, LocalDate to, ForecastMethod method, int horizon) {

  public WalkForwardPlan {
    Objects.requireNonNull(from, "from");
    Objects.requireNonNull(to, "to");
    Objects.requireNonNull(method, "method");
    if (from.isAfter(to)) {
      throw new IllegalArgumentException("from must not be after to: " + from + " > " + to);
    }
    // Se repite el límite de Forecaster para fallar antes de recorrer el periodo: sin ningún corte
    // evaluable, Forecaster no llegaría a comprobarlo.
    if (horizon < 1 || horizon > Forecaster.MAX_HORIZON) {
      throw new IllegalArgumentException(
          "horizon must be in [1, " + Forecaster.MAX_HORIZON + "]: " + horizon);
    }
  }

  boolean includes(LocalDate date) {
    return !date.isBefore(from) && !date.isAfter(to);
  }
}
