package com.simulator.domain.option;

public record VolatilitySurfaceParameters(
    double volatilityRiskPremium, double skew, double meanReversionSpeed) {

  public VolatilitySurfaceParameters {
    requireNonNegative(volatilityRiskPremium, "La prima de riesgo de volatilidad");
    requireNonNegative(skew, "El skew");
    // Con κ = 0 la reversión se indetermina (división por κ en la varianza total).
    if (!(Double.isFinite(meanReversionSpeed) && meanReversionSpeed > 0)) {
      throw new IllegalArgumentException(
          "La velocidad de reversión debe ser finita y positiva: " + meanReversionSpeed);
    }
  }

  // La negación rechaza también NaN, que falla toda comparación.
  static double requireNonNegative(double value, String name) {
    if (!(Double.isFinite(value) && value >= 0)) {
      throw new IllegalArgumentException(name + " debe ser finito y no negativo: " + value);
    }
    return value;
  }
}
