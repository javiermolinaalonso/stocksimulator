package com.simulator.domain.calibration;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// dividendYield y marketDividend son los de la instantánea: la IV del motor no depende de q, y
// el informe debe poder decir de dónde sale el q con el que se filtró el mercado.
public record SnapshotComparison(
    String symbol,
    LocalDate date,
    SnapshotStatus status,
    double dividendYield,
    boolean marketDividend,
    List<ContractComparison> contracts,
    Map<ExclusionReason, Integer> exclusions) {

  public SnapshotComparison {
    Objects.requireNonNull(symbol, "symbol");
    Objects.requireNonNull(date, "date");
    Objects.requireNonNull(status, "status");
    contracts = List.copyOf(contracts);
    // new EnumMap<>(map) falla con un mapa vacío que no sea EnumMap; putAll no.
    Map<ExclusionReason, Integer> counts = new EnumMap<>(ExclusionReason.class);
    counts.putAll(exclusions);
    exclusions = Collections.unmodifiableMap(counts);
  }
}
