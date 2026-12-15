package com.simulator.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Camino con la volatilidad diaria en log que el modelo preveía para la sesión siguiente, leída al
 * cierre de cada sesión: {@code forecastDailyLogVolatilities.get(t)} es σ(t+1 | t).
 */
public record PathWithVolatility(SimulatedPath path, List<Double> forecastDailyLogVolatilities) {

  public PathWithVolatility {
    Objects.requireNonNull(path, "path");
    Objects.requireNonNull(forecastDailyLogVolatilities, "forecastDailyLogVolatilities");
    forecastDailyLogVolatilities = List.copyOf(forecastDailyLogVolatilities);
    if (forecastDailyLogVolatilities.size() != path.candles().size()) {
      throw new IllegalArgumentException("forecasts must have one value per candle");
    }
    for (double forecast : forecastDailyLogVolatilities) {
      if (!Double.isFinite(forecast) || forecast < 0) {
        throw new IllegalArgumentException("forecasts must be finite and non-negative");
      }
    }
  }
}
