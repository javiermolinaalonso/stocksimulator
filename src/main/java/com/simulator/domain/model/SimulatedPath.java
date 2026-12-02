package com.simulator.domain.model;

import java.util.List;
import java.util.Objects;

public record SimulatedPath(int index, List<Candle> candles) {

  public SimulatedPath {
    if (index < 0) {
      throw new IllegalArgumentException("index must be >= 0");
    }
    Objects.requireNonNull(candles, "candles");
    if (candles.isEmpty()) {
      throw new IllegalArgumentException("candles must not be empty");
    }
    candles = List.copyOf(candles);
  }
}
