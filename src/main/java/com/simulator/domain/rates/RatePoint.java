package com.simulator.domain.rates;

import java.time.LocalDate;
import java.util.Objects;

/** Tipo anual continuo de una serie en una fecha, ya convertido desde su cotización. */
public record RatePoint(LocalDate date, RateSeries series, double rate) {

  public RatePoint {
    Objects.requireNonNull(date, "date");
    Objects.requireNonNull(series, "series");
    if (!Double.isFinite(rate)) {
      throw new IllegalArgumentException("El tipo debe ser finito: " + rate);
    }
  }

  public double tenorYears() {
    return series.tenorYears();
  }
}
