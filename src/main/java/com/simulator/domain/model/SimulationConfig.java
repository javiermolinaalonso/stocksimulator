package com.simulator.domain.model;

import com.simulator.domain.engine.GeometricBrownianMotionModel;
import java.time.LocalDate;
import java.util.Objects;

public record SimulationConfig(
    String ticker,
    LocalDate startDate,
    int days,
    int paths,
    long seed,
    double initialPrice,
    PriceModelSettings model) {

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
    Objects.requireNonNull(model, "model");
  }

  // Transición de #56: api sigue construyendo y leyendo deriva y volatilidad hasta #109.
  public SimulationConfig(
      String ticker,
      LocalDate startDate,
      int days,
      int paths,
      long seed,
      double initialPrice,
      double annualDrift,
      double annualVolatility) {
    this(
        ticker,
        startDate,
        days,
        paths,
        seed,
        initialPrice,
        new GeometricBrownianMotionModel().settings(annualDrift, annualVolatility));
  }

  public double annualDrift() {
    return Double.parseDouble(model.parameters().get("annualDrift"));
  }

  public double annualVolatility() {
    return Double.parseDouble(model.parameters().get("annualVolatility"));
  }

  public SimulationConfig withTicker(String newTicker) {
    return new SimulationConfig(newTicker, startDate, days, paths, seed, initialPrice, model);
  }
}
