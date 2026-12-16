package com.simulator.domain.rates;

import java.time.LocalDate;
import java.util.Objects;

/** Cierre bruto de una serie tal como lo da la fuente, antes de convertirlo a tipo continuo. */
public record RateQuote(LocalDate date, double quote) {

  public RateQuote {
    Objects.requireNonNull(date, "date");
    if (!Double.isFinite(quote)) {
      throw new IllegalArgumentException("La cotización debe ser finita: " + quote);
    }
  }
}
