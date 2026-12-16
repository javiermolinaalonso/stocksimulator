package com.simulator.domain.calibration;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// marketDividend distingue un q que vino de IBKR de uno que se tomó por defecto, para que el
// informe pueda decir de dónde sale.
public record PreparedSnapshot(
    String symbol,
    LocalDate date,
    double spot,
    double dividendYield,
    boolean marketDividend,
    List<PreparedContract> contracts,
    Map<ExclusionReason, Integer> exclusions) {

  public PreparedSnapshot {
    Objects.requireNonNull(symbol, "symbol");
    Objects.requireNonNull(date, "date");
    contracts = List.copyOf(contracts);
    // new EnumMap<>(map) falla con un mapa vacío que no sea EnumMap; putAll no.
    Map<ExclusionReason, Integer> counts = new EnumMap<>(ExclusionReason.class);
    counts.putAll(exclusions);
    exclusions = Collections.unmodifiableMap(counts);
  }
}
