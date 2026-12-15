package com.simulator.domain.option;

public record OptionActivityParameters(
    double volumeRatio,
    double openInterestRatio,
    double distanceDecay,
    double tenorScaleYears,
    double noiseVolatility) {

  public OptionActivityParameters {
    VolatilitySurfaceParameters.requireNonNegative(
        volumeRatio, "La proporción de volumen sobre el subyacente");
    VolatilitySurfaceParameters.requireNonNegative(
        openInterestRatio, "La proporción de open interest sobre el subyacente");
    VolatilitySurfaceParameters.requireNonNegative(
        distanceDecay, "El decaimiento por distancia al ATM");
    // La escala divide al plazo en exp(-T / escala): con 0 el volumen se indetermina.
    if (!(Double.isFinite(tenorScaleYears) && tenorScaleYears > 0)) {
      throw new IllegalArgumentException(
          "La escala de plazo debe ser finita y positiva: " + tenorScaleYears);
    }
    VolatilitySurfaceParameters.requireNonNegative(
        noiseVolatility, "La volatilidad del ruido de actividad");
  }

  // Valores a calibrar con #60; esta es la única copia.
  public static OptionActivityParameters standard() {
    return new OptionActivityParameters(0.005, 0.02, 0.8, 0.25, 0.5);
  }
}
