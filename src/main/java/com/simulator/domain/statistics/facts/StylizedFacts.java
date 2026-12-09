package com.simulator.domain.statistics.facts;

import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.model.Candle;
import java.util.List;
import java.util.Objects;

public record StylizedFacts(int returns, List<FactSection> sections) {

  // CA-8 de #55: por debajo de unos 5 años de sesiones la curtosis, las colas y el apalancamiento
  // no son fiables.
  public static final int RELIABLE_RETURNS =
      5 * GeometricBrownianMotion.DEFAULT_TRADING_DAYS_PER_YEAR;

  public StylizedFacts {
    sections = List.copyOf(sections);
  }

  // Todos los caminos con la misma longitud: la media de caminos (CA-7) promedia métricas del
  // mismo n, y ese n es el que informa el resumen.
  public static StylizedFacts of(List<List<Candle>> paths) {
    Objects.requireNonNull(paths, "paths");
    if (paths.isEmpty()) {
      throw new IllegalArgumentException("at least one path is required");
    }
    int candles = paths.getFirst().size();
    if (paths.stream().anyMatch(path -> path.size() != candles)) {
      throw new IllegalArgumentException("all paths must have the same number of candles");
    }
    List<ReturnSeries> series = paths.stream().map(ReturnSeries::of).toList();
    return new StylizedFacts(
        series.getFirst().size(),
        List.of(
            ReturnDistribution.of(series),
            ReturnMemory.of(series),
            LeverageEffect.of(series),
            GapsAndVolume.of(series)));
  }

  public boolean shortSample() {
    return returns < RELIABLE_RETURNS;
  }
}
