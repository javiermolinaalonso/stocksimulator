package com.simulator.domain.forecast;

import com.simulator.domain.model.Candle;
import java.util.List;
import java.util.Objects;

// Las listas no se copian: hay miles de cortes sobre la misma serie y el llamador pasa vistas de
// una lista inmutable.
public record HorizonForecast(
    List<Candle> history, PriceDistribution distribution, List<Candle> future) {

  public HorizonForecast {
    Objects.requireNonNull(distribution, "distribution");
    if (history.isEmpty() || future.isEmpty()) {
      throw new IllegalArgumentException("history and future must not be empty");
    }
    if (!future.getFirst().date().isAfter(history.getLast().date())) {
      throw new IllegalArgumentException("future must start after the cut");
    }
  }

  public Candle cut() {
    return history.getLast();
  }

  public int cutIndex() {
    return history.size() - 1;
  }

  public Candle expiry() {
    return future.getLast();
  }

  public int horizon() {
    return future.size();
  }
}
