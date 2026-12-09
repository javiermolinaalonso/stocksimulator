package com.simulator.domain.market;

import java.time.LocalDate;
import java.util.Objects;

// Tipos envueltos a propósito: la fuente de mercado entrega sesiones sin datos (festivos,
// suspensiones) como null, y AdjustedCandles decide qué hacer con ellas.
public record MarketSession(
    LocalDate date,
    Double open,
    Double high,
    Double low,
    Double close,
    Double adjustedClose,
    Long volume) {

  public MarketSession {
    Objects.requireNonNull(date, "date");
  }
}
