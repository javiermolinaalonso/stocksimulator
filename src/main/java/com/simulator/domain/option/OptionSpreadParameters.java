package com.simulator.domain.option;

public record OptionSpreadParameters(
    double atTheMoneyHalfSpread, double otmHalfSpreadSlope, double minimumHalfSpreadOfSpot) {

  public OptionSpreadParameters {
    VolatilitySurfaceParameters.requireNonNegative(
        atTheMoneyHalfSpread, "La semihorquilla relativa ATM");
    VolatilitySurfaceParameters.requireNonNegative(
        otmHalfSpreadSlope, "La pendiente de la semihorquilla OTM");
    VolatilitySurfaceParameters.requireNonNegative(
        minimumHalfSpreadOfSpot, "La semihorquilla mínima sobre el spot");
  }

  // Valores a calibrar con #60; esta es la única copia.
  public static OptionSpreadParameters standard() {
    return new OptionSpreadParameters(0.01, 0.05, 0.00005);
  }
}
