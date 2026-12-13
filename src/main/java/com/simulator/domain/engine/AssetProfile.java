package com.simulator.domain.engine;

import java.util.Objects;

/**
 * Valores de un tipo de activo para cada parámetro de los modelos, más su cadena oculta de
 * regímenes. Los dos primeros son fracciones (0.08 = 8 %). Los rangos no se validan aquí: dependen
 * del modelo que los reciba.
 */
public record AssetProfile(
    String id,
    String name,
    double annualDrift,
    double annualVolatility,
    double alpha,
    double beta,
    double gamma,
    double degreesOfFreedom,
    MarketRegimeChain regimes) {

  public AssetProfile {
    if (Objects.requireNonNull(id, "id").isBlank()) {
      throw new IllegalArgumentException("id must not be blank");
    }
    if (Objects.requireNonNull(name, "name").isBlank()) {
      throw new IllegalArgumentException("name must not be blank");
    }
    Objects.requireNonNull(regimes, "regimes");
  }
}
