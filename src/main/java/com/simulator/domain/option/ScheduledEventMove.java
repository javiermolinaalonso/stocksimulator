package com.simulator.domain.option;

import java.time.LocalDate;
import java.util.Objects;

public record ScheduledEventMove(LocalDate date, double logMoveVolatility) {

  public ScheduledEventMove {
    Objects.requireNonNull(date, "date");
    VolatilitySurfaceParameters.requireNonNegative(
        logMoveVolatility, "La volatilidad del salto del evento");
  }
}
