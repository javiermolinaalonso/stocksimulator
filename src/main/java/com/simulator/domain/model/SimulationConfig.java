package com.simulator.domain.model;

import java.time.LocalDate;
import java.util.Objects;

public record SimulationConfig(
    String ticker,
    LocalDate startDate,
    int days,
    int paths,
    long seed,
    double initialPrice,
    double annualDrift,
    double annualVolatility) {

  public SimulationConfig {
    if (ticker == null || ticker.isBlank()) {
      throw new IllegalArgumentException("ticker must not be blank");
    }
    Objects.requireNonNull(startDate, "startDate");
    if (days < 1) {
      throw new IllegalArgumentException("days must be >= 1");
    }
    if (paths < 1) {
      throw new IllegalArgumentException("paths must be >= 1");
    }
    if (!Double.isFinite(initialPrice) || initialPrice <= 0) {
      throw new IllegalArgumentException("initialPrice must be finite and positive");
    }
    if (!Double.isFinite(annualDrift)) {
      throw new IllegalArgumentException("annualDrift must be finite");
    }
    if (!Double.isFinite(annualVolatility) || annualVolatility < 0) {
      throw new IllegalArgumentException("annualVolatility must be finite and non-negative");
    }
  }

  public SimulationConfig withTicker(String newTicker) {
    return new SimulationConfig(
        newTicker, startDate, days, paths, seed, initialPrice, annualDrift, annualVolatility);
  }
}
